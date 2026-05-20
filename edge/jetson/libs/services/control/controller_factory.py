"""Factories that assemble control controllers from Jetson hardware config."""

from __future__ import annotations

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.config import RobotConfig
from jetson.libs.control import (
    CombinedDriveConfig,
    CombinedDriveController,
    DEFAULT_PWM_FREQUENCY,
    MDD10AConfig,
    MotorChannelConfig,
    ServoChannelConfig,
    ServoDriveConfig,
)


def build_combined_drive_controller(
    robot_config: RobotConfig | None = None,
    *,
    servo_enabled: bool | None = None,
) -> CombinedDriveController:
    drive_section = robot_config.drive if robot_config is not None else {}
    control_section = robot_config.control if robot_config is not None else {}
    servo_section = control_section.get("servo", {})
    if not isinstance(servo_section, dict):
        servo_section = {}

    if servo_enabled is None:
        servo_enabled = bool(servo_section.get("enabled", True))

    pwm_frequency = int(drive_section.get("pwm_frequency_hz", DEFAULT_PWM_FREQUENCY))
    servo_config = ServoDriveConfig(
        servos={
            _servo_config_name(slot, servo_section): _servo_channel_config(slot, servo_section)
            for slot in _servo_slots()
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
        pwm_frequency=pwm_frequency,
    )
    return CombinedDriveController(
        config=CombinedDriveConfig(
            motor=motor_config,
            servos=servo_config,
            enable_servos=servo_enabled,
        )
    )


def _servo_slots():
    return (
        HARDWARE_PINS.servos.head_x,
        HARDWARE_PINS.servos.head_y,
        HARDWARE_PINS.servos.front_left_x,
        HARDWARE_PINS.servos.front_left_y,
        HARDWARE_PINS.servos.front_right_x,
        HARDWARE_PINS.servos.front_right_y,
        HARDWARE_PINS.servos.rear_left_x,
        HARDWARE_PINS.servos.rear_right_x,
    )


def _servo_channel_config(slot, servo_section: dict) -> ServoChannelConfig:
    source = _servo_field_source(servo_section, slot.name)
    min_angle = _clamped_float(
        _first_present(source, ("min", "min_angle", "minimum"), slot.min_angle),
        0.0,
        180.0,
    )
    max_angle = _clamped_float(
        _first_present(source, ("max", "max_angle", "maximum"), slot.max_angle),
        0.0,
        180.0,
    )
    if min_angle > max_angle:
        min_angle, max_angle = max_angle, min_angle
    home_angle = _clamped_float(
        _first_present(source, ("home", "home_angle"), slot.home_angle),
        min_angle,
        max_angle,
    )
    min_duty_cycle = int(
        _first_present(source, ("min_duty_cycle", "min_duty"), slot.min_duty_cycle)
    )
    max_duty_cycle = int(
        _first_present(source, ("max_duty_cycle", "max_duty"), slot.max_duty_cycle)
    )
    if min_duty_cycle > max_duty_cycle:
        min_duty_cycle, max_duty_cycle = max_duty_cycle, min_duty_cycle
    return ServoChannelConfig(
        channel=int(_first_present(source, ("channel",), slot.channel)),
        min_duty_cycle=min_duty_cycle,
        max_duty_cycle=max_duty_cycle,
        min_angle=min_angle,
        max_angle=max_angle,
        home_angle=home_angle,
    )


def _servo_config_name(slot, servo_section: dict) -> str:
    source = _servo_field_source(servo_section, slot.name)
    name = _first_present(source, ("servo_name", "name"))
    if isinstance(name, str) and name.strip():
        return name.strip()

    field_to_servo_name = servo_section.get("field_to_servo_name", {})
    if isinstance(field_to_servo_name, dict):
        name = field_to_servo_name.get(slot.name)
        if isinstance(name, str) and name.strip():
            return name.strip()
    return slot.name


def _servo_field_source(servo_section: dict, field_name: str) -> dict:
    fields = servo_section.get("fields", {})
    if not isinstance(fields, dict):
        return {}
    source = fields.get(field_name, {})
    return source if isinstance(source, dict) else {}


def _first_present(source: dict, names: tuple[str, ...], default=None):
    for name in names:
        if name in source:
            return source[name]
    return default


def _clamped_float(value, minimum: float, maximum: float) -> float:
    number = float(value)
    return max(minimum, min(maximum, number))
