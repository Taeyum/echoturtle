import asyncio
import errno
import json
import logging
import os
import socket
import sys
from dataclasses import dataclass
from typing import Optional

import websockets

# Add parent directory to path for imports.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../.."))

try:
    from jetson.configs.hardware.pins import HARDWARE_PINS
    from jetson.libs.control import (
        CombinedDriveConfig,
        CombinedDriveController,
        DEFAULT_PWM_FREQUENCY,
        MDD10AConfig,
        MotorChannelConfig,
        ServoChannelConfig,
        ServoDriveConfig,
    )
except ModuleNotFoundError as exc:
    if exc.name == "board":
        raise SystemExit(
            "Missing Python package 'board'. Run this app with the virtualenv interpreter, for example:\n"
            "  sudo .venv/bin/python jetson/apps/server.py"
        ) from exc
    raise


LOG_LEVEL = os.getenv("LOG_LEVEL", "INFO").upper()
logging.basicConfig(
    level=getattr(logging, LOG_LEVEL, logging.INFO),
    format="[%(levelname)s] %(message)s",
)
logger = logging.getLogger(__name__)


def get_local_ip() -> str:
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
            sock.connect(("8.8.8.8", 80))
            return sock.getsockname()[0]
    except OSError:
        return "127.0.0.1"


@dataclass
class MotorCommand:
    left: float = 0.0
    right: float = 0.0

    def clamp(self):
        self.left = max(-1.0, min(1.0, float(self.left)))
        self.right = max(-1.0, min(1.0, float(self.right)))


@dataclass
class ServoCommand:
    head_x: Optional[float] = None
    head_y: Optional[float] = None
    front_left_x: Optional[float] = None
    front_left_y: Optional[float] = None
    front_right_x: Optional[float] = None
    front_right_y: Optional[float] = None
    rear_left_x: Optional[float] = None
    rear_right_x: Optional[float] = None

    def clamp(self):
        for attr in (
            "head_x",
            "head_y",
            "front_left_x",
            "front_left_y",
            "front_right_x",
            "front_right_y",
            "rear_left_x",
            "rear_right_x",
        ):
            value = getattr(self, attr)
            if value is not None:
                setattr(self, attr, max(-1.0, min(1.0, float(value))))


@dataclass
class ControlCommand:
    timestamp: int
    motors: MotorCommand
    servos: ServoCommand

    @staticmethod
    def from_json(data: dict) -> Optional["ControlCommand"]:
        if data.get("type") != "control":
            return None

        try:
            drive_data = data.get("drive", {})
            motors = MotorCommand(
                left=drive_data.get("left", 0.0),
                right=drive_data.get("right", 0.0),
            )
            motors.clamp()

            head_data = data.get("head", {})
            front_left_data = data.get("front_left", {})
            front_right_data = data.get("front_right", {})
            rear_left_data = data.get("rear_left", {})
            rear_right_data = data.get("rear_right", {})

            servos = ServoCommand(
                head_x=head_data.get("x"),
                head_y=head_data.get("y"),
                front_left_x=front_left_data.get("x"),
                front_left_y=front_left_data.get("y"),
                front_right_x=front_right_data.get("x"),
                front_right_y=front_right_data.get("y"),
                rear_left_x=rear_left_data.get("x", rear_left_data.get("y")),
                rear_right_x=rear_right_data.get("x", rear_right_data.get("y")),
            )
            servos.clamp()

            return ControlCommand(
                timestamp=int(data.get("timestamp", 0)),
                motors=motors,
                servos=servos,
            )
        except (TypeError, ValueError) as exc:
            logger.error("JSON parsing failed: %s", exc)
            return None


class ControlHandler:
    INVERTED_SERVO_FIELDS = {
        "front_left_y",
    }

    SERVO_NAME_BY_FIELD = {
        "head_x": HARDWARE_PINS.servos.head_x.name,
        "head_y": HARDWARE_PINS.servos.head_y.name,
        "front_left_x": HARDWARE_PINS.servos.front_left_x.name,
        "front_left_y": HARDWARE_PINS.servos.front_left_y.name,
        "front_right_x": HARDWARE_PINS.servos.front_right_x.name,
        "front_right_y": HARDWARE_PINS.servos.front_right_y.name,
        "rear_left_x": HARDWARE_PINS.servos.rear_left_x.name,
        "rear_right_x": HARDWARE_PINS.servos.rear_right_x.name,
    }

    def __init__(self, controller: CombinedDriveController):
        self.controller = controller

    async def handle_message(self, message: str) -> bool:
        logger.debug("RECV raw=%s", message)
        try:
            data = json.loads(message)
        except json.JSONDecodeError as exc:
            logger.error("JSON decode failed: %s", exc)
            return False

        command = ControlCommand.from_json(data)
        if command is None:
            logger.debug("IGNORE non-control message=%s", data)
            return False

        servo_angles = self._servo_angles_from_command(command.servos)
        logger.debug(
            "PARSED ts=%s motors=(left=%.2f right=%.2f) servos=%s",
            command.timestamp,
            command.motors.left,
            command.motors.right,
            servo_angles,
        )
        self.controller.set_motor_speeds(command.motors.left, command.motors.right)
        self.controller.set_servo_angles(servo_angles)
        logger.info(
            "CONTROL ts=%s left=%.2f right=%.2f servos=%s",
            command.timestamp,
            command.motors.left,
            command.motors.right,
            servo_angles,
        )
        return True

    def stop_all(self):
        logger.info("STOP all actuators")
        self.controller.stop_motors()
        self.controller.home_servos()

    def _servo_angles_from_command(self, command: ServoCommand) -> dict[str, float]:
        angles = {}
        for field_name, servo_name in self.SERVO_NAME_BY_FIELD.items():
            value = getattr(command, field_name)
            if value is None:
                continue
            angles[servo_name] = self._normalized_to_angle(
                value,
                invert=field_name in self.INVERTED_SERVO_FIELDS,
            )
        return angles

    def _normalized_to_angle(self, value: float, invert: bool = False) -> float:
        normalized = max(-1.0, min(1.0, float(value)))
        if invert:
            normalized *= -1.0
        return (normalized + 1.0) * 90.0


def build_controller() -> CombinedDriveController:
    servo_defaults = (
        HARDWARE_PINS.servos.head_x,
        HARDWARE_PINS.servos.head_y,
        HARDWARE_PINS.servos.front_left_x,
        HARDWARE_PINS.servos.front_left_y,
        HARDWARE_PINS.servos.front_right_x,
        HARDWARE_PINS.servos.front_right_y,
        HARDWARE_PINS.servos.rear_left_x,
        HARDWARE_PINS.servos.rear_right_x,
    )
    servo_config = ServoDriveConfig(
        servos={
            slot.name: ServoChannelConfig(
                channel=slot.channel,
                min_duty_cycle=slot.min_duty_cycle,
                max_duty_cycle=slot.max_duty_cycle,
                min_angle=slot.min_angle,
                max_angle=slot.max_angle,
                home_angle=slot.home_angle,
            )
            for slot in servo_defaults
        }
    )
    motor_config = MDD10AConfig(
        left=MotorChannelConfig(
            pwm_pin=HARDWARE_PINS.mdd10a.left_pwm_pin,
            dir_pin=HARDWARE_PINS.mdd10a.left_dir_pin,
            forward_high=HARDWARE_PINS.mdd10a.left_forward_high,
        ),
        right=MotorChannelConfig(
            pwm_pin=HARDWARE_PINS.mdd10a.right_pwm_pin,
            dir_pin=HARDWARE_PINS.mdd10a.right_dir_pin,
            forward_high=HARDWARE_PINS.mdd10a.right_forward_high,
        ),
        pwm_frequency=DEFAULT_PWM_FREQUENCY,
    )
    return CombinedDriveController(
        config=CombinedDriveConfig(
            motor=motor_config,
            servos=servo_config,
        )
    )


async def websocket_handler(websocket, handler: ControlHandler):
    logger.info("CONNECT %s", websocket.remote_address)
    try:
        async for message in websocket:
            await handler.handle_message(message)
    except websockets.exceptions.ConnectionClosed:
        logger.info("DISCONNECT %s", websocket.remote_address)
    finally:
        logger.info("SESSION cleanup for %s", websocket.remote_address)
        handler.stop_all()


async def main():
    controller = build_controller()
    controller.setup()
    controller.home_servos()
    handler = ControlHandler(controller)

    host = os.getenv("HOST", "0.0.0.0")
    port = int(os.getenv("PORT", "8765"))

    try:
        async with websockets.serve(
            lambda websocket: websocket_handler(websocket, handler),
            host,
            port,
        ):
            local_ip = get_local_ip()
            logger.info("SERVER ws://%s:%s started", host, port)
            logger.info("SERVER local endpoint ws://%s:%s", local_ip, port)
            await asyncio.Future()
    except OSError as exc:
        if exc.errno == errno.EADDRINUSE:
            logger.error("Port %s is already in use", port)
            raise SystemExit(1) from exc
        raise
    finally:
        controller.cleanup()
        logger.info("SERVER stopped")


if __name__ == "__main__":
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        logger.info("INTERRUPT server stopped by user")
