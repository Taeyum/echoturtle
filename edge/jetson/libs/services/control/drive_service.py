"""High-level drive control service."""

from __future__ import annotations

import logging
from dataclasses import dataclass
from typing import TYPE_CHECKING

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.config import RobotConfig
from jetson.libs.services.control.commands import (
    ControlCommand,
    MotorCommand,
    SERVO_FIELDS,
    ServoCommand,
)

if TYPE_CHECKING:
    from jetson.libs.control import CombinedDriveController


logger = logging.getLogger(__name__)
MOTOR_FIELDS = ("left", "right")


@dataclass(frozen=True)
class MotorLimitConfig:
    min_speed: float = -1.0
    max_speed: float = 1.0
    inverted: bool = False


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
        motor_limit_by_side: dict[str, MotorLimitConfig] | None = None,
        inverted_servo_fields: set[str] | None = None,
        servo_name_by_field: dict[str, str] | None = None,
        normalized_min_angle: float = 0.0,
        normalized_max_angle: float = 180.0,
    ):
        self.controller = controller
        self.motor_limit_by_side = _complete_motor_limits(motor_limit_by_side)
        self.inverted_servo_fields = (
            {"front_left_y"} if inverted_servo_fields is None else inverted_servo_fields
        )
        self.servo_name_by_field = servo_name_by_field or dict(self.DEFAULT_SERVO_NAME_BY_FIELD)
        self.normalized_min_angle = float(normalized_min_angle)
        self.normalized_max_angle = float(normalized_max_angle)
        self._last_motor_speeds = {side: 0.0 for side in MOTOR_FIELDS}
        self._last_servo_angles_by_field = self._home_servo_angles_by_field()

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

        inverted_fields_raw = servo_cfg.get(
            "invert_fields",
            ["front_left_y"] if "invert_fields" not in servo_cfg else [],
        )
        if not isinstance(inverted_fields_raw, (list, tuple, set)):
            inverted_fields_raw = []
        inverted_fields = {
            item
            for item in inverted_fields_raw
            if isinstance(item, str) and item in SERVO_FIELDS
        }
        field_configs = servo_cfg.get("fields", {})
        if not isinstance(field_configs, dict):
            field_configs = {}
        for field_name in SERVO_FIELDS:
            field_cfg = field_configs.get(field_name, {})
            if not isinstance(field_cfg, dict):
                continue
            inverted = _optional_bool_from_mapping(
                field_cfg,
                ("invert", "inverted", "reverse", "reversed"),
            )
            if inverted is None:
                continue
            if inverted:
                inverted_fields.add(field_name)
            else:
                inverted_fields.discard(field_name)

        name_by_field = dict(cls.DEFAULT_SERVO_NAME_BY_FIELD)
        override_map = servo_cfg.get("field_to_servo_name", {})
        if isinstance(override_map, dict):
            for field_name, servo_name in override_map.items():
                if field_name not in SERVO_FIELDS:
                    continue
                if not isinstance(servo_name, str) or not servo_name.strip():
                    continue
                name_by_field[field_name] = servo_name.strip()
        for field_name in SERVO_FIELDS:
            field_cfg = field_configs.get(field_name, {})
            if not isinstance(field_cfg, dict):
                continue
            servo_name = _first_present(field_cfg, ("servo_name", "name"))
            if isinstance(servo_name, str) and servo_name.strip():
                name_by_field[field_name] = servo_name.strip()

        return cls(
            controller,
            motor_limit_by_side=_motor_limits_from_config(
                control_cfg.get("motors", control_cfg.get("motor", {}))
            ),
            inverted_servo_fields=inverted_fields,
            servo_name_by_field=name_by_field,
            normalized_min_angle=float(servo_cfg.get("normalized_min_angle", 0.0)),
            normalized_max_angle=float(servo_cfg.get("normalized_max_angle", 180.0)),
        )

    def setup(self):
        self.controller.setup()
        self.controller.home_servos()
        self._last_motor_speeds = {side: 0.0 for side in MOTOR_FIELDS}
        self._last_servo_angles_by_field = self._home_servo_angles_by_field()

    def apply_command(self, command: ControlCommand) -> dict[str, float]:
        motor_speeds = self.motor_speeds_from_command(command.motors)
        servo_angles_by_field = self.servo_angles_by_field_from_command(command.servos)
        servo_angles = self._servo_name_angles_from_field_angles(servo_angles_by_field)
        logger.debug(
            "CONTROL parsed ts=%s motors=(left=%.2f right=%.2f) servos=%s",
            command.timestamp,
            motor_speeds["left"],
            motor_speeds["right"],
            servo_angles,
        )
        self.controller.set_motor_speeds(motor_speeds["left"], motor_speeds["right"])
        self.controller.set_servo_angles(servo_angles)
        self._last_motor_speeds = dict(motor_speeds)
        self._last_servo_angles_by_field.update(servo_angles_by_field)
        logger.info(
            "CONTROL ts=%s left=%.2f right=%.2f servos=%s",
            command.timestamp,
            motor_speeds["left"],
            motor_speeds["right"],
            servo_angles,
        )
        return servo_angles

    def stop_all(self):
        logger.info("STOP all actuators")
        self.controller.stop_motors()
        self.controller.home_servos()
        self._last_motor_speeds = {side: 0.0 for side in MOTOR_FIELDS}
        self._last_servo_angles_by_field = self._home_servo_angles_by_field()

    def cleanup(self):
        self.controller.cleanup()

    def servo_angles_from_command(self, command: ServoCommand) -> dict[str, float]:
        return self._servo_name_angles_from_field_angles(
            self.servo_angles_by_field_from_command(command)
        )

    def servo_angles_by_field_from_command(self, command: ServoCommand) -> dict[str, float]:
        angles = {}
        for field_name in SERVO_FIELDS:
            value = getattr(command, field_name)
            if value is None:
                continue
            angles[field_name] = self.normalized_to_angle(
                value,
                invert=field_name in self.inverted_servo_fields,
            )
        return angles

    def motor_speeds_from_command(self, command: MotorCommand) -> dict[str, float]:
        speeds = {}
        for side in MOTOR_FIELDS:
            value = float(getattr(command, side))
            limit = self.motor_limit_by_side[side]
            if limit.inverted:
                value *= -1.0
            speeds[side] = max(limit.min_speed, min(limit.max_speed, value))
        return speeds

    def status_payload(self) -> dict:
        return {
            "status": "ok",
            "motors": {
                side: {
                    "speed": _rounded_float(self._last_motor_speeds.get(side, 0.0)),
                    "min": _rounded_float(self.motor_limit_by_side[side].min_speed),
                    "max": _rounded_float(self.motor_limit_by_side[side].max_speed),
                    "inverted": self.motor_limit_by_side[side].inverted,
                }
                for side in MOTOR_FIELDS
            },
            "servos": {
                field_name: {
                    "name": self.servo_name_by_field[field_name],
                    "angle_deg": _rounded_float(
                        self._last_servo_angles_by_field.get(
                            field_name,
                            self.normalized_to_angle(0.0),
                        )
                    ),
                    "home_deg": _rounded_float(
                        self._home_angle_for_field(field_name)
                    ),
                    "inverted": field_name in self.inverted_servo_fields,
                }
                for field_name in SERVO_FIELDS
            },
        }

    def normalized_to_angle(self, value: float, invert: bool = False) -> float:
        if self.normalized_max_angle <= self.normalized_min_angle:
            raise ValueError("normalized_max_angle must be greater than normalized_min_angle")
        normalized = max(-1.0, min(1.0, float(value)))
        if invert:
            normalized *= -1.0
        span = self.normalized_max_angle - self.normalized_min_angle
        return self.normalized_min_angle + ((normalized + 1.0) / 2.0) * span

    def _servo_name_angles_from_field_angles(
        self,
        servo_angles_by_field: dict[str, float],
    ) -> dict[str, float]:
        return {
            self.servo_name_by_field[field_name]: angle
            for field_name, angle in servo_angles_by_field.items()
        }

    def _home_servo_angles_by_field(self) -> dict[str, float]:
        return {
            field_name: self._home_angle_for_field(field_name)
            for field_name in SERVO_FIELDS
        }

    def _home_angle_for_field(self, field_name: str) -> float:
        servo_name = self.servo_name_by_field[field_name]
        controller_config = getattr(self.controller, "config", None)
        servo_config = getattr(controller_config, "servos", None)
        servos = getattr(servo_config, "servos", {})
        servo = servos.get(servo_name) if isinstance(servos, dict) else None
        if servo is None:
            return self.normalized_to_angle(0.0)
        return float(servo.home_angle)


def _complete_motor_limits(
    limits: dict[str, MotorLimitConfig] | None,
) -> dict[str, MotorLimitConfig]:
    result = {side: MotorLimitConfig() for side in MOTOR_FIELDS}
    if limits:
        result.update({side: limits[side] for side in MOTOR_FIELDS if side in limits})
    return result


def _motor_limits_from_config(config) -> dict[str, MotorLimitConfig]:
    if not isinstance(config, dict):
        config = {}
    result: dict[str, MotorLimitConfig] = {}
    for side in MOTOR_FIELDS:
        source = config.get(side, {})
        if not isinstance(source, dict):
            source = {}
        min_speed = _clamped_float(
            _first_present(source, ("min", "min_speed", "minimum"), -1.0),
            -1.0,
            0.0,
        )
        max_speed = _clamped_float(
            _first_present(source, ("max", "max_speed", "maximum"), 1.0),
            0.0,
            1.0,
        )
        result[side] = MotorLimitConfig(
            min_speed=min_speed,
            max_speed=max_speed,
            inverted=bool(
                _optional_bool_from_mapping(
                    source,
                    ("invert", "inverted", "reverse", "reversed"),
                    default=False,
                )
            ),
        )
    return result


def _first_present(source: dict, names: tuple[str, ...], default=None):
    for name in names:
        if name in source:
            return source[name]
    return default


def _optional_bool_from_mapping(
    source: dict,
    names: tuple[str, ...],
    default: bool | None = None,
) -> bool | None:
    for name in names:
        if name not in source:
            continue
        value = source[name]
        if isinstance(value, bool):
            return value
        return str(value).strip().lower() in ("1", "true", "yes", "on")
    return default


def _clamped_float(value, minimum: float, maximum: float) -> float:
    number = float(value)
    return max(minimum, min(maximum, number))


def _rounded_float(value: float) -> float:
    return round(float(value), 3)
