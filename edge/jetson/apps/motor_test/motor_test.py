import argparse
import time

import Jetson.GPIO as GPIO


DEFAULT_PWM1_PIN = 32
DEFAULT_DIR1_PIN = 31
DEFAULT_PWM2_PIN = 33
DEFAULT_DIR2_PIN = 29
DEFAULT_PWM_FREQUENCY = 1000
DEFAULT_DUTIES = [10, 15, 20]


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
        default="10,15,20",
        help="Comma-separated duty cycle list in percent (default: 10,15,20)",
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
        return DEFAULT_DUTIES
    return duties


def level_from_name(name):
    return GPIO.HIGH if name == "high" else GPIO.LOW


def run_direction(channel_name, dir_name, dir_level, duties, pwm, dir_pin, step_seconds, stop_seconds, settle_seconds):
    print(f"{channel_name} {dir_name}: DIR={'HIGH' if dir_level == GPIO.HIGH else 'LOW'}")
    GPIO.output(dir_pin, dir_level)
    time.sleep(settle_seconds)

    for duty in duties:
        print(f"{channel_name} {dir_name}: duty={duty:.1f}%")
        pwm.ChangeDutyCycle(duty)
        time.sleep(step_seconds)

    print(f"{channel_name} {dir_name}: stop")
    pwm.ChangeDutyCycle(0)
    time.sleep(stop_seconds)


def run_channel(channel_name, pwm_pin, dir_pin, forward_level, duties, frequency, step_seconds, stop_seconds, settle_seconds, reverse_too):
    reverse_level = GPIO.LOW if forward_level == GPIO.HIGH else GPIO.HIGH

    GPIO.setup(pwm_pin, GPIO.OUT)
    GPIO.setup(dir_pin, GPIO.OUT, initial=forward_level)

    pwm = GPIO.PWM(pwm_pin, frequency)
    print(
        f"Starting {channel_name}: pwm_pin={pwm_pin}, dir_pin={dir_pin}, "
        f"frequency={frequency}Hz, duties={duties}"
    )

    try:
        pwm.start(0)
        run_direction(
            channel_name,
            "forward",
            forward_level,
            duties,
            pwm,
            dir_pin,
            step_seconds,
            stop_seconds,
            settle_seconds,
        )
        if reverse_too:
            run_direction(
                channel_name,
                "reverse",
                reverse_level,
                duties,
                pwm,
                dir_pin,
                step_seconds,
                stop_seconds,
                settle_seconds,
            )
    finally:
        try:
            pwm.ChangeDutyCycle(0)
        except Exception:
            pass
        try:
            pwm.stop()
        except Exception:
            pass


def main():
    args = parse_args()
    duties = parse_duties(args.duties)

    GPIO.setwarnings(False)
    GPIO.setmode(GPIO.BOARD)

    try:
        run_channel(
            "channel1",
            args.pwm1_pin,
            args.dir1_pin,
            level_from_name(args.forward1_value),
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
                args.pwm2_pin,
                args.dir2_pin,
                level_from_name(args.forward2_value),
                duties,
                args.frequency,
                args.step_seconds,
                args.stop_seconds,
                args.settle_seconds,
                not args.forward_only and args.reverse_too,
            )
    finally:
        try:
            GPIO.cleanup()
        except Exception:
            pass
        print("GPIO cleaned up.")


if __name__ == "__main__":
    main()
