import argparse
import os
import sys
import time
from dataclasses import fields

# Allow direct script execution from anywhere, including `sudo .../python path/to/script.py`.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.control import ServoChannelConfig, ServoDriveConfig, ServoDriveController


def parse_args():
    parser = argparse.ArgumentParser(
        description="Test PCA9685 servo channels one by one with a limited travel range."
    )
    parser.add_argument(
        "--travel-ratio",
        type=float,
        default=0.5,
        help="Fraction of home-to-endpoint travel to test (default: 0.5)",
    )
    parser.add_argument(
        "--step-seconds",
        type=float,
        default=1.0,
        help="Seconds to hold each position (default: 2.0)",
    )
    parser.add_argument(
        "--repeat",
        type=int,
        default=1,
        help="Number of times to run the full channel sequence (default: 1)",
    )
    return parser.parse_args()


def servo_slots():
    slots = [getattr(HARDWARE_PINS.servos, field.name) for field in fields(HARDWARE_PINS.servos)]
    return sorted(slots, key=lambda slot: slot.channel)


def build_config(slots):
    return ServoDriveConfig(
        servos={
            slot.name: ServoChannelConfig(
                channel=slot.channel,
                min_duty_cycle=slot.min_duty_cycle,
                max_duty_cycle=slot.max_duty_cycle,
                min_angle=slot.min_angle,
                max_angle=slot.max_angle,
                home_angle=slot.home_angle,
            )
            for slot in slots
        }
    )


def clamp_ratio(value):
    if value < 0.0 or value > 1.0:
        raise ValueError(f"Invalid travel ratio: {value}. Use 0.0 to 1.0.")
    return value


def angle_between(home_angle, target_angle, ratio):
    return home_angle + (target_angle - home_angle) * ratio


def run_servo_sequence(controller, slot, travel_ratio, step_seconds):
    home_angle = slot.home_angle
    max_angle = angle_between(home_angle, slot.max_angle, travel_ratio)
    min_angle = angle_between(home_angle, slot.min_angle, travel_ratio)

    positions = [
        ("max/ratio", max_angle),
        ("min/ratio", min_angle),
        ("home", home_angle),
    ]

    print(f"channel={slot.channel} name={slot.name}")
    for label, angle in positions:
        print(f"  {label}: angle={angle:.1f}")
        controller.set_angle(slot.name, angle)
        time.sleep(step_seconds)


def home_all_servos(controller, step_seconds):
    print("all channels: home")
    controller.move_all_home()
    time.sleep(step_seconds)


def main():
    args = parse_args()
    travel_ratio = clamp_ratio(args.travel_ratio)
    slots = servo_slots()

    with ServoDriveController(config=build_config(slots)) as controller:
        for repeat_index in range(args.repeat):
            print(f"=== servo pass {repeat_index + 1}/{args.repeat}, travel_ratio={travel_ratio:.2f} ===")
            home_all_servos(controller, args.step_seconds)
            for slot in slots:
                run_servo_sequence(controller, slot, travel_ratio, args.step_seconds)


if __name__ == "__main__":
    main()
