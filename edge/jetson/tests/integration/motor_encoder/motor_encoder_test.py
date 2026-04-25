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
        description="Drive the motors and watch encoder counts at the same time."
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
        "--duties",
        type=str,
        default="20,30",
        help="Comma-separated duty cycle list in percent (default: 20,30)",
    )
    parser.add_argument(
        "--duration",
        type=float,
        default=3.0,
        help="Seconds to hold each maneuver (default: 3.0)",
    )
    parser.add_argument(
        "--sample-interval",
        type=float,
        default=0.1,
        help="Seconds between encoder samples (default: 0.1)",
    )
    parser.add_argument(
        "--stop-seconds",
        type=float,
        default=1.0,
        help="Seconds to wait after stopping between maneuvers (default: 1.0)",
    )
    parser.add_argument(
        "--maneuvers",
        type=str,
        default="forward,reverse",
        help="Comma-separated maneuvers: forward,reverse,spin_left,spin_right (default: forward,reverse)",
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


def parse_maneuvers(raw_value):
    available = {
        "forward": (1.0, 1.0),
        "reverse": (-1.0, -1.0),
        "spin_left": (-1.0, 1.0),
        "spin_right": (1.0, -1.0),
    }
    maneuvers = []
    for chunk in raw_value.split(","):
        name = chunk.strip()
        if not name:
            continue
        if name not in available:
            valid_names = ",".join(available)
            raise ValueError(f"Unknown maneuver: {name}. Use one of: {valid_names}.")
        maneuvers.append((name, *available[name]))
    if not maneuvers:
        raise ValueError("No maneuvers provided.")
    return maneuvers


def level_from_name(name):
    return name == "high"


def duty_to_speed(duty, sign):
    return (duty / 100.0) * sign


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


def run_maneuver(motor, encoder, name, left_sign, right_sign, duty, args):
    left_speed = duty_to_speed(duty, left_sign)
    right_speed = duty_to_speed(duty, right_sign)
    print(f"\n=== {name} duty={duty:.1f}% left={left_speed:.2f} right={right_speed:.2f} ===")

    encoder.reset()
    start = sample_encoders(encoder, args.poll)
    start_time = time.monotonic()
    last = start
    last_time = start_time

    motor.set_motor_speeds(left_speed, right_speed)
    try:
        while True:
            now = time.monotonic()
            if now - start_time >= args.duration:
                break
            time.sleep(args.sample_interval)
            current = sample_encoders(encoder, args.poll)
            elapsed = max(time.monotonic() - last_time, 1e-6)
            left_delta = current["left_count"] - last["left_count"]
            right_delta = current["right_count"] - last["right_count"]
            print(
                "  "
                f"L count={current['left_count']:7d} delta={left_delta:5d} cps={left_delta / elapsed:8.1f} "
                f"state={format_state(current['left_state'])} invalid={current['left_invalid']:4d} "
                f"R count={current['right_count']:7d} delta={right_delta:5d} cps={right_delta / elapsed:8.1f} "
                f"state={format_state(current['right_state'])} invalid={current['right_invalid']:4d}"
            )
            last = current
            last_time = time.monotonic()
    finally:
        motor.stop()

    end = sample_encoders(encoder, args.poll)
    total_time = max(time.monotonic() - start_time, 1e-6)
    left_total = end["left_count"] - start["left_count"]
    right_total = end["right_count"] - start["right_count"]
    print(
        "summary: "
        f"L total={left_total} avg_cps={left_total / total_time:.1f} invalid={end['left_invalid']} "
        f"R total={right_total} avg_cps={right_total / total_time:.1f} invalid={end['right_invalid']}"
    )
    time.sleep(args.stop_seconds)
    return {
        "duty": duty,
        "maneuver": name,
        "left_speed": left_speed,
        "right_speed": right_speed,
        "left_total": left_total,
        "right_total": right_total,
        "left_avg_cps": left_total / total_time,
        "right_avg_cps": right_total / total_time,
        "left_invalid": end["left_invalid"],
        "right_invalid": end["right_invalid"],
    }


def print_final_summary(results):
    if not results:
        return

    print("\n=== final summary ===")
    print(
        "duty  maneuver    left_spd right_spd | "
        "L_total L_avg_cps L_invalid | R_total R_avg_cps R_invalid"
    )
    for result in results:
        print(
            f"{result['duty']:>4.1f}  "
            f"{result['maneuver']:<10} "
            f"{result['left_speed']:>8.2f} {result['right_speed']:>9.2f} | "
            f"{result['left_total']:>7d} {result['left_avg_cps']:>9.1f} {result['left_invalid']:>9d} | "
            f"{result['right_total']:>7d} {result['right_avg_cps']:>9.1f} {result['right_invalid']:>9d}"
        )


def main():
    args = parse_args()
    duties = parse_float_list(args.duties, "duty cycle", minimum=0.0, maximum=100.0)
    maneuvers = parse_maneuvers(args.maneuvers)

    print(
        "motor encoder integration test "
        f"motor L=({args.pwm1_pin},{args.dir1_pin}) R=({args.pwm2_pin},{args.dir2_pin}) "
        f"encoder L=({HARDWARE_PINS.encoder.left_a_pin},{HARDWARE_PINS.encoder.left_b_pin}) "
        f"R=({HARDWARE_PINS.encoder.right_a_pin},{HARDWARE_PINS.encoder.right_b_pin})"
    )

    results = []
    with build_motor(args) as motor, DualMotorEncoderDriver() as encoder:
        for duty in duties:
            for name, left_sign, right_sign in maneuvers:
                results.append(run_maneuver(motor, encoder, name, left_sign, right_sign, duty, args))

    print_final_summary(results)


if __name__ == "__main__":
    main()
