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


def build_combined_drive_controller(robot_config: RobotConfig | None = None) -> CombinedDriveController:
    drive_section = robot_config.drive if robot_config is not None else {}
    pwm_frequency = int(drive_section.get("pwm_frequency_hz", DEFAULT_PWM_FREQUENCY))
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
