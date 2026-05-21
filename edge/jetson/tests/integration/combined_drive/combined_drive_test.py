import argparse
import os
import sys
import threading
import time
from dataclasses import fields

# Allow direct script execution from anywhere, including `sudo .../python path/to/script.py`.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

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
            "Missing Python package 'board'. Run this script with the virtualenv interpreter, for example:\n"
            "  sudo .venv/bin/python jetson/tests/integration/combined_drive/combined_drive_test.py"
        ) from exc
    raise


DEFAULT_PWM1_PIN = HARDWARE_PINS.mdd10a.left_pwm_pin
DEFAULT_DIR1_PIN = HARDWARE_PINS.mdd10a.left_dir_pin
DEFAULT_PWM2_PIN = HARDWARE_PINS.mdd10a.right_pwm_pin
DEFAULT_DIR2_PIN = HARDWARE_PINS.mdd10a.right_dir_pin

def parse_args():
    parser = argparse.ArgumentParser(
        description="Test concurrent MDD10A DC motor and PCA9685 servo control."
    )
    parser.add_argument("--pwm1-pin", type=int, default=DEFAULT_PWM1_PIN)
    parser.add_argument("--dir1-pin", type=int, default=DEFAULT_DIR1_PIN)
    parser.add_argument("--pwm2-pin", type=int, default=DEFAULT_PWM2_PIN)
    parser.add_argument("--dir2-pin", type=int, default=DEFAULT_DIR2_PIN)
    parser.add_argument(
        "--frequency",
        type=int,
        default=DEFAULT_PWM_FREQUENCY,
        help=f"DC motor PWM frequency in Hz (default: {DEFAULT_PWM_FREQUENCY})",
    )
    parser.add_argument(
        "--duties",
        type=str,
        default="20",
        help="Comma-separated spin duty cycle list in percent (default: 20)",
    )
    parser.add_argument("--step-seconds", type=float, default=1.0)
    parser.add_argument("--stop-seconds", type=float, default=1.0)
    parser.add_argument("--settle-seconds", type=float, default=0.2)
    parser.add_argument(
        "--spin-direction",
        choices=["left", "right"],
        default="left",
        help="In-place spin direction while the servo sweep is running (default: left)",
    )
    parser.add_argument(
        "--forward1-value",
        choices=["high", "low"],
        default="high" if HARDWARE_PINS.mdd10a.left_forward_high else "low",
    )
    parser.add_argument(
        "--forward2-value",
        choices=["high", "low"],
        default="high" if HARDWARE_PINS.mdd10a.right_forward_high else "low",
    )
    parser.add_argument(
        "--servo-travel-ratio",
        type=float,
        default=0.5,
        help="Fraction of home-to-endpoint servo travel to test (default: 0.5)",
    )
    parser.add_argument("--servo-step-seconds", type=float, default=1.0)
    return parser.parse_args()


def parse_float_list(raw_value, value_name, minimum=None, maximum=None):
    values = []
    for chunk in raw_value.split(","):
        chunk = chunk.strip()
        if not chunk:
            continue
        value = float(chunk)
        if minimum is not None and value < minimum:
            raise ValueError(f"Invalid {value_name}: {value}. Minimum is {minimum}.")
        if maximum is not None and value > maximum:
            raise ValueError(f"Invalid {value_name}: {value}. Maximum is {maximum}.")
        values.append(value)
    if not values:
        raise ValueError(f"No {value_name} values provided.")
    return values


def level_from_name(name):
    return name == "high"


def duty_to_speed(duty, sign):
    return (duty / 100.0) * sign


def clamp_ratio(value):
    if value < 0.0 or value > 1.0:
        raise ValueError(f"Invalid servo travel ratio: {value}. Use 0.0 to 1.0.")
    return value


def angle_between(home_angle, target_angle, ratio):
    return home_angle + (target_angle - home_angle) * ratio


def servo_slots():
    slots = [getattr(HARDWARE_PINS.servos, field.name) for field in fields(HARDWARE_PINS.servos)]
    return sorted(slots, key=lambda slot: slot.channel)


def sleep_until_stopped(stop_event, seconds):
    return stop_event.wait(timeout=max(0.0, seconds))


def run_spin_until_stopped(robot, duties, spin_direction, step_seconds, stop_seconds, settle_seconds, stop_event):
    left_sign, right_sign = (-1.0, 1.0) if spin_direction == "left" else (1.0, -1.0)
    try:
        while not stop_event.is_set():
            for duty in duties:
                if stop_event.is_set():
                    break
                left_speed = duty_to_speed(duty, left_sign)
                right_speed = duty_to_speed(duty, right_sign)
                print(
                    f"spin_{spin_direction}: duty={duty:.1f}%, "
                    f"left={left_speed:.2f}, right={right_speed:.2f}"
                )
                if sleep_until_stopped(stop_event, settle_seconds):
                    break
                robot.set_motor_speeds(left_speed, right_speed)
                if sleep_until_stopped(stop_event, step_seconds):
                    break
    finally:
        print("spin: stop")
        robot.stop_motors()
        time.sleep(stop_seconds)


def servo_worker(robot, slots, travel_ratio, step_seconds, stop_event):
    print(f"servo sweep: all channels home, travel_ratio={travel_ratio:.2f}")
    robot.home_servos()
    if sleep_until_stopped(stop_event, step_seconds):
        return

    for slot in slots:
        home_angle = slot.home_angle
        max_angle = angle_between(home_angle, slot.max_angle, travel_ratio)
        min_angle = angle_between(home_angle, slot.min_angle, travel_ratio)
        positions = [
            ("max/ratio", max_angle),
            ("min/ratio", min_angle),
            ("home", home_angle),
        ]
        print(f"servo channel={slot.channel} name={slot.name}")
        for label, angle in positions:
            if stop_event.is_set():
                return
            print(f"  {label}: angle={angle:.1f}")
            robot.set_servo_angle(slot.name, angle)
            if sleep_until_stopped(stop_event, step_seconds):
                return


def build_config(args):
    return CombinedDriveConfig(
        motor=MDD10AConfig(
            left=MotorChannelConfig(
                pwm_pin=args.pwm1_pin,
                dir_pin=args.dir1_pin,
                forward_high=level_from_name(args.forward1_value),
            ),
            right=MotorChannelConfig(
                pwm_pin=args.pwm2_pin,
                dir_pin=args.dir2_pin,
                forward_high=level_from_name(args.forward2_value),
            ),
            pwm_frequency=args.frequency,
        ),
        servos=ServoDriveConfig(
            servos={
                slot.name: ServoChannelConfig(
                    channel=slot.channel,
                    min_duty_cycle=slot.min_duty_cycle,
                    max_duty_cycle=slot.max_duty_cycle,
                    min_angle=slot.min_angle,
                    max_angle=slot.max_angle,
                    home_angle=slot.home_angle,
                )
                for slot in servo_slots()
            }
        ),
    )


def main():
    args = parse_args()
    duties = parse_float_list(args.duties, "duty cycle", minimum=0.0, maximum=100.0)
    servo_travel_ratio = clamp_ratio(args.servo_travel_ratio)
    slots = servo_slots()
    stop_event = threading.Event()

    with CombinedDriveController(config=build_config(args)) as robot:
        motor_worker = threading.Thread(
            target=run_spin_until_stopped,
            args=(
                robot,
                duties,
                args.spin_direction,
                args.step_seconds,
                args.stop_seconds,
                args.settle_seconds,
                stop_event,
            ),
            daemon=True,
        )
        motor_worker.start()
        try:
            servo_worker(robot, slots, servo_travel_ratio, args.servo_step_seconds, stop_event)
        finally:
            stop_event.set()
            motor_worker.join(timeout=args.stop_seconds + 1.0)


if __name__ == "__main__":
    main()
