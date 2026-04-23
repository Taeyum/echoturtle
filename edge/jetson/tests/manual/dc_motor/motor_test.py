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
        help="Only test channel 1",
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
        default="10,50,100",
        help="Comma-separated duty cycle list in percent (default: 10,50,100)",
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
        "--reverse-too",
        action="store_true",
        default=True,
        help="Also test the opposite direction after the first pass (default: enabled)",
    )
    parser.add_argument(
        "--forward-only",
        action="store_true",
        help="Skip the reverse-direction pass",
    )
    parser.add_argument(
        "--forward1-value",
        choices=["high", "low"],
        default="high",
        help="Logic level treated as forward direction on DIR1 (default: high)",
    )
    parser.add_argument(
        "--forward2-value",
        choices=["high", "low"],
        default="high",
        help="Logic level treated as forward direction on DIR2 (default: high)",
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
        return [10, 50, 100]
    return duties


def level_from_name(name):
    return name == "high"


def duty_to_speed(dir_is_forward, duty):
    speed = duty / 100.0
    return speed if dir_is_forward else -speed


def run_direction(channel_name, dir_name, dir_is_forward, duties, apply_speed, step_seconds, stop_seconds, settle_seconds):
    print(f"{channel_name} {dir_name}: speed_sign={'+' if dir_is_forward else '-'}")
    time.sleep(settle_seconds)

    for duty in duties:
        print(f"{channel_name} {dir_name}: duty={duty:.1f}%")
        apply_speed(duty_to_speed(dir_is_forward, duty))
        time.sleep(step_seconds)

    print(f"{channel_name} {dir_name}: stop")
    apply_speed(0.0)
    time.sleep(stop_seconds)


def run_channel(channel_name, apply_speed, duties, frequency, step_seconds, stop_seconds, settle_seconds, reverse_too):
    print(
        f"Starting {channel_name}: frequency={frequency}Hz, duties={duties}"
    )

    run_direction(
        channel_name,
        "forward",
        True,
        duties,
        apply_speed,
        step_seconds,
        stop_seconds,
        settle_seconds,
    )
    if reverse_too:
        run_direction(
            channel_name,
            "reverse",
            False,
            duties,
            apply_speed,
            step_seconds,
            stop_seconds,
            settle_seconds,
        )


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
        run_channel(
            "channel1",
            lambda speed: controller.set_motor_speeds(speed, 0.0),
            duties,
            args.frequency,
            args.step_seconds,
            args.stop_seconds,
            args.settle_seconds,
            not args.forward_only and args.reverse_too,
        )

        if not args.disable_channel2:
            run_channel(
                "channel2",
                lambda speed: controller.set_motor_speeds(0.0, speed),
                duties,
                args.frequency,
                args.step_seconds,
                args.stop_seconds,
                args.settle_seconds,
                not args.forward_only and args.reverse_too,
            )
    finally:
        controller.cleanup()
        print("GPIO cleaned up.")


if __name__ == "__main__":
    main()
