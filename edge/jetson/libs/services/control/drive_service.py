"""High-level drive control service."""

from __future__ import annotations

import logging
from typing import TYPE_CHECKING

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.config import RobotConfig
from jetson.libs.services.control.commands import ControlCommand, SERVO_FIELDS, ServoCommand

if TYPE_CHECKING:
    from jetson.libs.control import CombinedDriveController


logger = logging.getLogger(__name__)


class DriveControlService:
    DEFAULT_SERVO_NAME_BY_FIELD = {
        "head_x": HARDWARE_PINS.servos.head_x.name,
        "head_y": HARDWARE_PINS.servos.head_y.name,
        "front_left_x": HARDWARE_PINS.servos.front_left_x.name,
        "front_left_y": HARDWARE_PINS.servos.front_left_y.name,
        "front_right_x": HARDWARE_PINS.servos.front_right_x.name,
        "front_right_y": HARDWARE_PINS.servos.front_right_y.name,
        "rear_left_x": HARDWARE_PINS.servos.rear_left_x.name,
        "rear_right_x": HARDWARE_PINS.servos.rear_right_x.name,
    }

    def __init__(
        self,
        controller: "CombinedDriveController",
        *,
        inverted_servo_fields: set[str] | None = None,
        servo_name_by_field: dict[str, str] | None = None,
        normalized_min_angle: float = 0.0,
        normalized_max_angle: float = 180.0,
    ):
        self.controller = controller
        self.inverted_servo_fields = inverted_servo_fields or {"front_left_y"}
        self.servo_name_by_field = servo_name_by_field or dict(self.DEFAULT_SERVO_NAME_BY_FIELD)
        self.normalized_min_angle = float(normalized_min_angle)
        self.normalized_max_angle = float(normalized_max_angle)

    @classmethod
    def from_robot_config(
        cls,
        controller: "CombinedDriveController",
        robot_config: RobotConfig,
    ) -> "DriveControlService":
        control_cfg = robot_config.control
        servo_cfg = control_cfg.get("servo", {})
        if not isinstance(servo_cfg, dict):
            servo_cfg = {}

        inverted_fields_raw = servo_cfg.get("invert_fields", ["front_left_y"])
        inverted_fields = {
            item
            for item in inverted_fields_raw
            if isinstance(item, str) and item in SERVO_FIELDS
        }

        name_by_field = dict(cls.DEFAULT_SERVO_NAME_BY_FIELD)
        override_map = servo_cfg.get("field_to_servo_name", {})
        if isinstance(override_map, dict):
            for field_name, servo_name in override_map.items():
                if field_name not in SERVO_FIELDS:
                    continue
                if not isinstance(servo_name, str) or not servo_name.strip():
                    continue
                name_by_field[field_name] = servo_name.strip()

        return cls(
            controller,
            inverted_servo_fields=inverted_fields or {"front_left_y"},
            servo_name_by_field=name_by_field,
            normalized_min_angle=float(servo_cfg.get("normalized_min_angle", 0.0)),
            normalized_max_angle=float(servo_cfg.get("normalized_max_angle", 180.0)),
        )

    def setup(self):
        self.controller.setup()
        self.controller.home_servos()

    def apply_command(self, command: ControlCommand) -> dict[str, float]:
        servo_angles = self.servo_angles_from_command(command.servos)
        logger.debug(
            "CONTROL parsed ts=%s motors=(left=%.2f right=%.2f) servos=%s",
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
        return servo_angles

    def stop_all(self):
        logger.info("STOP all actuators")
        self.controller.stop_motors()
        self.controller.home_servos()

    def cleanup(self):
        self.controller.cleanup()

    def servo_angles_from_command(self, command: ServoCommand) -> dict[str, float]:
        angles = {}
        for field_name in SERVO_FIELDS:
            value = getattr(command, field_name)
            if value is None:
                continue
            angles[self.servo_name_by_field[field_name]] = self.normalized_to_angle(
                value,
                invert=field_name in self.inverted_servo_fields,
            )
        return angles

    def normalized_to_angle(self, value: float, invert: bool = False) -> float:
        if self.normalized_max_angle <= self.normalized_min_angle:
            raise ValueError("normalized_max_angle must be greater than normalized_min_angle")
        normalized = max(-1.0, min(1.0, float(value)))
        if invert:
            normalized *= -1.0
        span = self.normalized_max_angle - self.normalized_min_angle
        return self.normalized_min_angle + ((normalized + 1.0) / 2.0) * span
