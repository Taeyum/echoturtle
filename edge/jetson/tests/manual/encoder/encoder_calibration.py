import argparse
import os
import sys
import time

# Allow direct script execution from anywhere, including `sudo .../python path/to/script.py`.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.control import DEFAULT_PWM_FREQUENCY
from jetson.libs.control.drivers.encoder import DualMotorEncoderDriver
from jetson.libs.control.drivers.mdd10a import MDD10AConfig, MDD10AController, MotorChannelConfig


DEFAULT_PWM1_PIN = HARDWARE_PINS.mdd10a.left_pwm_pin
DEFAULT_DIR1_PIN = HARDWARE_PINS.mdd10a.left_dir_pin
DEFAULT_PWM2_PIN = HARDWARE_PINS.mdd10a.right_pwm_pin
DEFAULT_DIR2_PIN = HARDWARE_PINS.mdd10a.right_dir_pin


def parse_args():
    parser = argparse.ArgumentParser(
        description="Slowly spin each wheel so the operator can stop at one visible wheel revolution."
    )
    parser.add_argument("--pwm1-pin", type=int, default=DEFAULT_PWM1_PIN)
    parser.add_argument("--dir1-pin", type=int, default=DEFAULT_DIR1_PIN)
    parser.add_argument("--pwm2-pin", type=int, default=DEFAULT_PWM2_PIN)
    parser.add_argument("--dir2-pin", type=int, default=DEFAULT_DIR2_PIN)
    parser.add_argument(
        "--frequency",
        type=int,
        default=DEFAULT_PWM_FREQUENCY,
        help=f"Motor PWM frequency in Hz (default: {DEFAULT_PWM_FREQUENCY})",
    )
    parser.add_argument(
        "--duty",
        type=float,
        default=8.0,
        help="Motor duty cycle percent for slow calibration spin (default: 8.0)",
    )
    parser.add_argument(
        "--turns",
        type=float,
        default=1.0,
        help="Visible wheel revolutions before pressing Ctrl-C (default: 1.0)",
    )
    parser.add_argument(
        "--wheel",
        choices=["left", "right", "both"],
        default="both",
        help="Wheel to calibrate (default: both)",
    )
    parser.add_argument(
        "--direction",
        choices=["forward", "reverse"],
        default="forward",
        help="Motor direction for calibration spin (default: forward)",
    )
    parser.add_argument(
        "--sample-interval",
        type=float,
        default=0.1,
        help="Seconds between status updates (default: 0.1)",
    )
    parser.add_argument(
        "--poll",
        action="store_true",
        help="Also poll encoder A/B states in the sample loop.",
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
    return parser.parse_args()


def level_from_name(name):
    return name == "high"


def clamp_duty(duty):
    if duty < 0.0 or duty > 100.0:
        raise ValueError(f"Invalid duty: {duty}. Use 0 to 100.")
    return duty


def build_motor(args):
    return MDD10AController(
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


def format_state(state):
    return f"{state:02b}"


def sample_encoders(encoder, poll):
    if poll:
        encoder.poll()
    left_snapshot, right_snapshot = encoder.get_snapshots()
    left_count, left_state, left_invalid = left_snapshot
    right_count, right_state, right_invalid = right_snapshot
    return {
        "left_count": left_count,
        "left_state": left_state,
        "left_invalid": left_invalid,
        "right_count": right_count,
        "right_state": right_state,
        "right_invalid": right_invalid,
    }


def speed_for_wheel(wheel, duty, direction):
    sign = 1.0 if direction == "forward" else -1.0
    speed = duty / 100.0 * sign
    if wheel == "left":
        return speed, 0.0
    if wheel == "right":
        return 0.0, speed
    raise ValueError(f"Unsupported wheel: {wheel}")


def count_delta(start, end, side):
    return end[f"{side}_count"] - start[f"{side}_count"]


def invalid_count(end, side):
    return end[f"{side}_invalid"]


def run_wheel_calibration(motor, encoder, wheel, args):
    duty = clamp_duty(args.duty)
    left_speed, right_speed = speed_for_wheel(wheel, duty, args.direction)

    print()
    print(f"=== {wheel} wheel calibration ===")
    print("Lift the robot so the wheel can spin freely.")
    print(f"Commanding {wheel} motor channel at duty={duty:.1f}% direction={args.direction}.")
    print(f"Watch the wheel that actually spins. Press Ctrl-C exactly after {args.turns:g} visible turn(s).")
    input("Press Enter to start...")

    encoder.reset()
    start = sample_encoders(encoder, args.poll)
    start_time = time.monotonic()
    last = start
    last_time = start_time

    motor.set_motor_speeds(left_speed, right_speed)
    try:
        while True:
            time.sleep(args.sample_interval)
            current = sample_encoders(encoder, args.poll)
            now = time.monotonic()
            elapsed = max(now - last_time, 1e-6)
            left_delta = current["left_count"] - last["left_count"]
            right_delta = current["right_count"] - last["right_count"]
            print(
                "\r"
                f"L count={current['left_count']:7d} cps={left_delta / elapsed:8.1f} "
                f"state={format_state(current['left_state'])} invalid={current['left_invalid']:4d} "
                f"R count={current['right_count']:7d} cps={right_delta / elapsed:8.1f} "
                f"state={format_state(current['right_state'])} invalid={current['right_invalid']:4d}",
                end="",
                flush=True,
            )
            last = current
            last_time = now
    except KeyboardInterrupt:
        print()
    finally:
        motor.stop()

    end = sample_encoders(encoder, args.poll)
    total_time = max(time.monotonic() - start_time, 1e-6)
    left_total = count_delta(start, end, "left")
    right_total = count_delta(start, end, "right")
    active_side = "left" if abs(left_total) >= abs(right_total) else "right"
    active_total = left_total if active_side == "left" else right_total
    expected_total = left_total if wheel == "left" else right_total
    counts_per_rev = abs(active_total) / args.turns
    direction_label = "normal" if active_total >= 0 else "inverted"
    active_invalid = invalid_count(end, active_side)

    print(
        f"result commanded={wheel}: "
        f"L count={left_total} R count={right_total} active_encoder={active_side} "
        f"turns={args.turns:g} counts_per_rev={counts_per_rev:.1f} "
        f"avg_cps={active_total / total_time:.1f} direction={direction_label} "
        f"invalid={active_invalid}"
    )
    if active_side != wheel and abs(active_total) > 0:
        print(
            "warning: commanded motor channel and active encoder do not match. "
            f"commanded={wheel}, active_encoder={active_side}, expected_count={expected_total}"
        )
    return {
        "commanded": wheel,
        "active_encoder": active_side,
        "left_count": left_total,
        "right_count": right_total,
        "counts_per_rev": counts_per_rev,
        "direction": direction_label,
        "invalid": active_invalid,
    }


def main():
    args = parse_args()
    wheels = ["left", "right"] if args.wheel == "both" else [args.wheel]
    results = []

    print(
        "encoder calibration "
        f"motor L=({args.pwm1_pin},{args.dir1_pin}) R=({args.pwm2_pin},{args.dir2_pin}) "
        f"encoder L=({HARDWARE_PINS.encoder.left_a_pin},{HARDWARE_PINS.encoder.left_b_pin}) "
        f"R=({HARDWARE_PINS.encoder.right_a_pin},{HARDWARE_PINS.encoder.right_b_pin})"
    )

    try:
        with build_motor(args) as motor, DualMotorEncoderDriver() as encoder:
            for wheel in wheels:
                results.append(run_wheel_calibration(motor, encoder, wheel, args))
    finally:
        print("\nsummary:")
        for result in results:
            print(
                f"  commanded={result['commanded']} active_encoder={result['active_encoder']} "
                f"L count={result['left_count']} R count={result['right_count']} "
                f"counts_per_rev={result['counts_per_rev']:.1f} "
                f"direction={result['direction']} invalid={result['invalid']}"
            )


if __name__ == "__main__":
    main()
