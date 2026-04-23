import os
import sys
import time

# Allow direct script execution from anywhere.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../.."))

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.control import DualMotorEncoderDriver


def main() -> int:
    print(
        "opened motor encoder console "
        f"L=({HARDWARE_PINS.encoder.left_a_pin},{HARDWARE_PINS.encoder.left_b_pin}) "
        f"R=({HARDWARE_PINS.encoder.right_a_pin},{HARDWARE_PINS.encoder.right_b_pin})"
    )

    prev_left = 0
    prev_right = 0
    prev_time = time.monotonic()
    try:
        with DualMotorEncoderDriver() as driver:
            while True:
                left_count, right_count = driver.get_counts()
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
                        f"left_count={left_count:7d} left_delta={left_delta:4d} left_cps={left_cps:8.1f} "
                        f"right_count={right_count:7d} right_delta={right_delta:4d} right_cps={right_cps:8.1f}"
                    ),
                    end="",
                    flush=True,
                )
                prev_left = left_count
                prev_right = right_count
                prev_time = now
                time.sleep(0.05)
    except KeyboardInterrupt:
        print("\nstopped by user")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
