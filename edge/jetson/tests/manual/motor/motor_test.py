import argparse
import os
import sys
import time

# Allow direct script execution from anywhere, including `sudo .../python path/to/script.py`.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.control.drivers.mdd10a import DEFAULT_PWM_FREQUENCY, MDD10AConfig, MDD10AController, MotorChannelConfig


DEFAULT_PWM1_PIN = HARDWARE_PINS.mdd10a.left_pwm_pin
DEFAULT_DIR1_PIN = HARDWARE_PINS.mdd10a.left_dir_pin
DEFAULT_PWM2_PIN = HARDWARE_PINS.mdd10a.right_pwm_pin
DEFAULT_DIR2_PIN = HARDWARE_PINS.mdd10a.right_dir_pin


def parse_args():
    parser = argparse.ArgumentParser(
        description="Test one or two MDD10A motor channels with Jetson GPIO PWM + DIR."
    )
    parser.add_argument("--pwm1-pin", type=int, default=DEFAULT_PWM1_PIN)
    parser.add_argument("--dir1-pin", type=int, default=DEFAULT_DIR1_PIN)
    parser.add_argument("--pwm2-pin", type=int, default=DEFAULT_PWM2_PIN)
    parser.add_argument("--dir2-pin", type=int, default=DEFAULT_DIR2_PIN)
    parser.add_argument(
        "--disable-channel2",
        action="store_true",
        help="Only test channel 1 forward/reverse instead of paired drive maneuvers",
    )
    parser.add_argument(
        "--frequency",
        type=int,
        default=DEFAULT_PWM_FREQUENCY,
        help=f"PWM frequency in Hz (default: {DEFAULT_PWM_FREQUENCY})",
    )
    parser.add_argument(
        "--duties",
        type=str,
        default="20,30",
        help="Comma-separated duty cycle list in percent (default: 20,30)",
    )
    parser.add_argument(
        "--step-seconds",
        type=float,
        default=2.0,
        help="Seconds to hold each duty value (default: 2.0)",
    )
    parser.add_argument(
        "--stop-seconds",
        type=float,
        default=1.0,
        help="Seconds to wait after setting duty to 0 (default: 1.0)",
    )
    parser.add_argument(
        "--settle-seconds",
        type=float,
        default=0.2,
        help="Seconds to wait after changing direction (default: 0.2)",
    )
    parser.add_argument(
        "--forward-only",
        action="store_true",
        help="Only run the forward maneuver",
    )
    parser.add_argument(
        "--forward1-value",
        choices=["high", "low"],
        default="high" if HARDWARE_PINS.mdd10a.left_forward_high else "low",
        help="Logic level treated as forward direction on DIR1 (default: pins.py)",
    )
    parser.add_argument(
        "--forward2-value",
        choices=["high", "low"],
        default="high" if HARDWARE_PINS.mdd10a.right_forward_high else "low",
        help="Logic level treated as forward direction on DIR2 (default: pins.py)",
    )
    return parser.parse_args()


def parse_duties(raw_value):
    duties = []
    for chunk in raw_value.split(","):
        chunk = chunk.strip()
        if not chunk:
            continue
        duty = float(chunk)
        if duty < 0 or duty > 100:
            raise ValueError(f"Invalid duty cycle: {duty}. Use 0 to 100.")
        duties.append(duty)
    if not duties:
        return [20, 30]
    return duties


def level_from_name(name):
    return name == "high"


def duty_to_speed(duty, sign):
    return (duty / 100.0) * sign


def run_maneuver(name, left_sign, right_sign, duty, apply_speeds, step_seconds, stop_seconds, settle_seconds):
    left_speed = duty_to_speed(duty, left_sign)
    right_speed = duty_to_speed(duty, right_sign)

    print(f"{name}: left={left_speed:.2f}, right={right_speed:.2f}")
    time.sleep(settle_seconds)
    apply_speeds(left_speed, right_speed)
    time.sleep(step_seconds)

    print(f"{name}: stop")
    apply_speeds(0.0, 0.0)
    time.sleep(stop_seconds)


def run_paired_drive_sequence(duties, frequency, apply_speeds, step_seconds, stop_seconds, settle_seconds, forward_only):
    maneuvers = [("forward", 1.0, 1.0)]
    if not forward_only:
        maneuvers.extend(
            [
                ("reverse", -1.0, -1.0),
                ("spin_left", -1.0, 1.0),
                ("spin_right", 1.0, -1.0),
            ]
        )

    print(f"Starting paired drive: frequency={frequency}Hz, duties={duties}")
    for duty in duties:
        print(f"=== duty={duty:.1f}% ===")
        for name, left_sign, right_sign in maneuvers:
            run_maneuver(
                name,
                left_sign,
                right_sign,
                duty,
                apply_speeds,
                step_seconds,
                stop_seconds,
                settle_seconds,
            )


def run_single_channel_sequence(channel_name, apply_speed, duties, frequency, step_seconds, stop_seconds, settle_seconds, forward_only):
    print(f"Starting {channel_name}: frequency={frequency}Hz, duties={duties}")
    signs = [("forward", 1.0)]
    if not forward_only:
        signs.append(("reverse", -1.0))

    for duty in duties:
        print(f"=== {channel_name} duty={duty:.1f}% ===")
        for name, sign in signs:
            speed = duty_to_speed(duty, sign)
            print(f"{channel_name} {name}: speed={speed:.2f}")
            time.sleep(settle_seconds)
            apply_speed(speed)
            time.sleep(step_seconds)
            print(f"{channel_name} {name}: stop")
            apply_speed(0.0)
            time.sleep(stop_seconds)


def main():
    args = parse_args()
    duties = parse_duties(args.duties)
    controller = MDD10AController(
        MDD10AConfig(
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
        )
    )

    try:
        controller.setup()
        if args.disable_channel2:
            run_single_channel_sequence(
                "channel1",
                lambda speed: controller.set_motor_speeds(speed, 0.0),
                duties,
                args.frequency,
                args.step_seconds,
                args.stop_seconds,
                args.settle_seconds,
                args.forward_only,
            )
        else:
            run_paired_drive_sequence(
                duties,
                args.frequency,
                controller.set_motor_speeds,
                args.step_seconds,
                args.stop_seconds,
                args.settle_seconds,
                args.forward_only,
            )
    finally:
        controller.cleanup()
        print("GPIO cleaned up.")


if __name__ == "__main__":
    main()
