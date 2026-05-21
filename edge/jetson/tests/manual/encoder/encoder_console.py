import argparse
import os
import sys
import time

# Allow direct script execution from anywhere.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.control import DualMotorEncoderDriver


def parse_args():
    parser = argparse.ArgumentParser(description="Watch raw dual motor encoder counts and GPIO states.")
    parser.add_argument(
        "--interval",
        type=float,
        default=0.05,
        help="Console refresh interval in seconds (default: 0.05)",
    )
    parser.add_argument(
        "--poll",
        action="store_true",
        help="Also poll A/B states in the console loop, useful when edge callbacks look unreliable.",
    )
    return parser.parse_args()


def format_state(state: int) -> str:
    return f"{state:02b}"


def main() -> int:
    args = parse_args()
    print(
        "opened motor encoder console "
        f"L=({HARDWARE_PINS.encoder.left_a_pin},{HARDWARE_PINS.encoder.left_b_pin}) "
        f"R=({HARDWARE_PINS.encoder.right_a_pin},{HARDWARE_PINS.encoder.right_b_pin}) "
        f"interval={args.interval:.3f}s poll={args.poll}"
    )

    prev_left = 0
    prev_right = 0
    prev_time = time.monotonic()
    try:
        with DualMotorEncoderDriver() as driver:
            while True:
                if args.poll:
                    driver.poll()
                left_snapshot, right_snapshot = driver.get_snapshots()
                left_count, left_state, left_invalid = left_snapshot
                right_count, right_state, right_invalid = right_snapshot
                now = time.monotonic()
                elapsed = max(now - prev_time, 1e-6)
                left_delta = left_count - prev_left
                right_delta = right_count - prev_right
                stamp = time.strftime("%H:%M:%S")
                left_cps = left_delta / elapsed
                right_cps = right_delta / elapsed
                print(
                    (
                        f"\r[{stamp}] "
                        f"L count={left_count:7d} delta={left_delta:4d} cps={left_cps:8.1f} "
                        f"state={format_state(left_state)} invalid={left_invalid:4d} "
                        f"R count={right_count:7d} delta={right_delta:4d} cps={right_cps:8.1f} "
                        f"state={format_state(right_state)} invalid={right_invalid:4d}"
                    ),
                    end="",
                    flush=True,
                )
                prev_left = left_count
                prev_right = right_count
                prev_time = now
                time.sleep(args.interval)
    except KeyboardInterrupt:
        print("\nstopped by user")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
