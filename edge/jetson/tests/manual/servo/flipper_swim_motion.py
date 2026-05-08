import argparse
import importlib.util
import math
import os
import sys
import time
from dataclasses import fields

# Allow direct script execution from anywhere, including `sudo .../python path/to/script.py`.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

from jetson.configs.hardware.pins import HARDWARE_PINS


FRONT_SERVO_NAMES = (
    "front_left_x",
    "front_left_y",
    "front_right_x",
    "front_right_y",
)
REAR_SERVO_NAMES = (
    "rear_left_x",
    "rear_right_x",
)

KEYFRAMES = (
    (0.00, (-1.0, -0.3, +1.0, +0.3)),
    (0.20, (-0.4, +1.0, +0.4, -1.0)),
    (0.65, (+1.0, +0.8, -1.0, -0.8)),
    (0.82, (+0.2, -0.2, -0.2, +0.2)),
    (1.00, (-1.0, -0.3, +1.0, +0.3)),
)
PREPARE_FACTORS = (-1.0, -1.0, +1.0, +1.0)


def parse_args():
    parser = argparse.ArgumentParser(
        description="Run a keyframed flipper swim motion using front X/Y and optional rear X servos."
    )
    parser.add_argument("--cycle-sec", type=float, default=3.0)
    parser.add_argument(
        "--center-mode",
        choices=("home", "range-mid"),
        default="home",
        help="How to derive default centers from servo config (default: home)",
    )
    parser.add_argument("--x-amp", type=float, default=None)
    parser.add_argument("--y-amp", type=float, default=None)
    parser.add_argument("--center-left-x", type=float, default=None)
    parser.add_argument("--center-left-y", type=float, default=None)
    parser.add_argument("--center-right-x", type=float, default=None)
    parser.add_argument("--center-right-y", type=float, default=None)
    parser.add_argument("--invert-x-left", type=float, choices=(-1.0, 1.0), default=-1.0)
    parser.add_argument("--invert-y-left", type=float, choices=(-1.0, 1.0), default=1.0)
    parser.add_argument("--invert-x-right", type=float, choices=(-1.0, 1.0), default=-1.0)
    parser.add_argument("--invert-y-right", type=float, choices=(-1.0, 1.0), default=1.0)
    parser.add_argument("--rear-x-amp", type=float, default=None)
    parser.add_argument("--center-rear-left-x", type=float, default=None)
    parser.add_argument("--center-rear-right-x", type=float, default=None)
    parser.add_argument("--invert-rear-x-left", type=float, choices=(-1.0, 1.0), default=1.0)
    parser.add_argument("--invert-rear-x-right", type=float, choices=(-1.0, 1.0), default=-1.0)
    parser.add_argument(
        "--rear-phase-offset",
        type=float,
        default=0.5,
        help="Rear X phase offset relative to front cycle, 0.0-1.0 (default: 0.5)",
    )
    parser.add_argument(
        "--rear",
        action=argparse.BooleanOptionalAction,
        default=True,
        help="Enable rear X servo motion (default: true)",
    )
    parser.add_argument("--update-hz", type=float, default=30.0)
    parser.add_argument(
        "--prepare-sec",
        type=float,
        default=3.0,
        help="Seconds to hold the raised/forward start pose before swimming (default: 3.0)",
    )
    parser.add_argument(
        "--cycles",
        type=float,
        default=0.0,
        help="Number of swim cycles to run; 0 means forever (default: 0)",
    )
    parser.add_argument(
        "--home-on-exit",
        action=argparse.BooleanOptionalAction,
        default=True,
        help="Move front servos home when the script exits (default: true)",
    )
    return parser.parse_args()


def servo_slots():
    slots = [getattr(HARDWARE_PINS.servos, field.name) for field in fields(HARDWARE_PINS.servos)]
    return {slot.name: slot for slot in slots}


def load_servo_drive_classes():
    servo_drive_path = os.path.join(
        os.path.dirname(__file__),
        "../../../../jetson/libs/control/drive/servo_drive.py",
    )
    spec = importlib.util.spec_from_file_location("_servo_drive_direct", servo_drive_path)
    if spec is None or spec.loader is None:
        raise ImportError(f"Unable to load servo_drive.py: {servo_drive_path}")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module.ServoChannelConfig, module.ServoDriveConfig, module.ServoDriveController


def build_config(slots, servo_channel_config, servo_drive_config):
    return servo_drive_config(
        servos={
            slot.name: servo_channel_config(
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


def validate_args(args):
    if args.cycle_sec <= 0.0:
        raise ValueError("--cycle-sec must be greater than 0")
    if args.x_amp is not None and args.x_amp < 0.0:
        raise ValueError("--x-amp must be 0 or greater")
    if args.y_amp is not None and args.y_amp < 0.0:
        raise ValueError("--y-amp must be 0 or greater")
    if args.rear_x_amp is not None and args.rear_x_amp < 0.0:
        raise ValueError("--rear-x-amp must be 0 or greater")
    if args.update_hz <= 0.0:
        raise ValueError("--update-hz must be greater than 0")
    if args.prepare_sec < 0.0:
        raise ValueError("--prepare-sec must be 0 or greater")
    if args.cycles < 0.0:
        raise ValueError("--cycles must be 0 or greater")


def default_center(slot, center_mode):
    if center_mode == "range-mid":
        return (float(slot.min_angle) + float(slot.max_angle)) / 2.0
    return float(slot.home_angle)


def safe_amplitude(slot, center):
    return max(0.0, min(float(center) - float(slot.min_angle), float(slot.max_angle) - float(center)))


def default_shared_amplitude(slots, centers):
    return min(safe_amplitude(slot, centers[slot.name]) for slot in slots)


def apply_servo_config_defaults(args, slots_by_name):
    front_center_fields = {
        "front_left_x": "center_left_x",
        "front_left_y": "center_left_y",
        "front_right_x": "center_right_x",
        "front_right_y": "center_right_y",
        "rear_left_x": "center_rear_left_x",
        "rear_right_x": "center_rear_right_x",
    }
    centers = {}
    for servo_name, attr_name in front_center_fields.items():
        value = getattr(args, attr_name)
        if value is None:
            value = default_center(slots_by_name[servo_name], args.center_mode)
            setattr(args, attr_name, value)
        centers[servo_name] = float(value)

    if args.x_amp is None:
        args.x_amp = default_shared_amplitude(
            (slots_by_name["front_left_x"], slots_by_name["front_right_x"]),
            centers,
        )
    if args.y_amp is None:
        args.y_amp = default_shared_amplitude(
            (slots_by_name["front_left_y"], slots_by_name["front_right_y"]),
            centers,
        )
    if args.rear_x_amp is None:
        args.rear_x_amp = default_shared_amplitude(
            (slots_by_name["rear_left_x"], slots_by_name["rear_right_x"]),
            centers,
        )


def catmull_rom(p0, p1, p2, p3, t):
    return 0.5 * (
        (2.0 * p1)
        + (-p0 + p2) * t
        + (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * t * t
        + (-p0 + 3.0 * p1 - 3.0 * p2 + p3) * t * t * t
    )


def clamp_factor(value):
    return max(-1.2, min(1.2, float(value)))


def periodic_keyframes():
    # Drop the duplicate 1.00 keyframe; phase wrapping supplies the closed loop.
    return KEYFRAMES[:-1]


def keyframe_at(index):
    frames = periodic_keyframes()
    return frames[index % len(frames)]


def factors_at_phase(phase):
    wrapped = phase % 1.0
    frames = periodic_keyframes()
    for index in range(len(frames)):
        phase_1, factors_1 = frames[index]
        phase_2, factors_2 = keyframe_at(index + 1)
        segment_end = phase_2 if phase_2 > phase_1 else phase_2 + 1.0
        sample_phase = wrapped if wrapped >= phase_1 else wrapped + 1.0
        if phase_1 <= sample_phase <= segment_end:
            local_t = (sample_phase - phase_1) / (segment_end - phase_1)
            _phase_0, factors_0 = keyframe_at(index - 1)
            _phase_3, factors_3 = keyframe_at(index + 2)
            return tuple(
                clamp_factor(
                    catmull_rom(
                        factors_0[item_index],
                        factors_1[item_index],
                        factors_2[item_index],
                        factors_3[item_index],
                        local_t,
                    )
                )
                for item_index in range(4)
            )
    return frames[0][1]


def clamp_servo_angle(angle):
    return max(0.0, min(180.0, float(angle)))


def front_flipper_angles_from_factors(args, factors):
    left_x_factor, left_y_factor, right_x_factor, right_y_factor = factors
    return {
        "front_left_x": clamp_servo_angle(
            args.center_left_x + left_x_factor * args.invert_x_left * args.x_amp
        ),
        "front_left_y": clamp_servo_angle(
            args.center_left_y + left_y_factor * args.invert_y_left * args.y_amp
        ),
        "front_right_x": clamp_servo_angle(
            args.center_right_x + right_x_factor * args.invert_x_right * args.x_amp
        ),
        "front_right_y": clamp_servo_angle(
            args.center_right_y + right_y_factor * args.invert_y_right * args.y_amp
        ),
    }


def front_flipper_angles(args, phase):
    return front_flipper_angles_from_factors(args, factors_at_phase(phase))


def prepare_pose_angles(args):
    return front_flipper_angles_from_factors(args, PREPARE_FACTORS)


def rear_flipper_angles(args, phase):
    rear_phase = (phase + args.rear_phase_offset) % 1.0
    factor = math.sin(2.0 * math.pi * rear_phase)
    return {
        "rear_left_x": clamp_servo_angle(
            args.center_rear_left_x + factor * args.invert_rear_x_left * args.rear_x_amp
        ),
        "rear_right_x": clamp_servo_angle(
            args.center_rear_right_x + factor * args.invert_rear_x_right * args.rear_x_amp
        ),
    }


def swim_angles(args, phase):
    angles = front_flipper_angles(args, phase)
    if args.rear:
        angles.update(rear_flipper_angles(args, phase))
    return angles


def prepare_angles(args):
    angles = prepare_pose_angles(args)
    if args.rear:
        angles.update(
            {
                "rear_left_x": clamp_servo_angle(args.center_rear_left_x),
                "rear_right_x": clamp_servo_angle(args.center_rear_right_x),
            }
        )
    return angles


def reached_cycle_limit(start_time, cycle_sec, cycles):
    if cycles <= 0.0:
        return False
    return (time.monotonic() - start_time) >= cycle_sec * cycles


def print_motion_summary(args):
    print("front flipper swim motion")
    print(f"  cycle_sec: {args.cycle_sec:.2f}")
    print(f"  center_mode: {args.center_mode}")
    print(f"  x_amp/y_amp: {args.x_amp:.1f}/{args.y_amp:.1f}")
    print(f"  rear: {args.rear} rear_x_amp={args.rear_x_amp:.1f} rear_phase_offset={args.rear_phase_offset:.2f}")
    print(
        "  centers: "
        f"L=({args.center_left_x:.1f}, {args.center_left_y:.1f}) "
        f"R=({args.center_right_x:.1f}, {args.center_right_y:.1f})"
    )
    print(
        "  invert: "
        f"Lx={args.invert_x_left:+.0f} Ly={args.invert_y_left:+.0f} "
        f"Rx={args.invert_x_right:+.0f} Ry={args.invert_y_right:+.0f} "
        f"RLx={args.invert_rear_x_left:+.0f} RRx={args.invert_rear_x_right:+.0f}"
    )
    print(f"  update_hz: {args.update_hz:.1f}")
    print(f"  prepare_sec: {args.prepare_sec:.1f}")
    print(f"  cycles: {'forever' if args.cycles <= 0.0 else args.cycles}")
    print("press Ctrl+C to stop")


def hold_prepare_pose(controller, args):
    if args.prepare_sec <= 0.0:
        return
    print(f"holding raised/forward start pose for {args.prepare_sec:.1f}s")
    controller.set_angles(prepare_angles(args))
    time.sleep(args.prepare_sec)


def run_motion(controller, args):
    print_motion_summary(args)
    hold_prepare_pose(controller, args)
    interval_s = 1.0 / args.update_hz
    start_time = time.monotonic()
    next_tick = start_time

    while not reached_cycle_limit(start_time, args.cycle_sec, args.cycles):
        elapsed_s = time.monotonic() - start_time
        phase = (elapsed_s / args.cycle_sec) % 1.0
        controller.set_angles(swim_angles(args, phase))

        next_tick += interval_s
        sleep_s = next_tick - time.monotonic()
        if sleep_s > 0.0:
            time.sleep(sleep_s)
        else:
            next_tick = time.monotonic()


def main():
    args = parse_args()
    validate_args(args)
    slots_by_name = servo_slots()
    apply_servo_config_defaults(args, slots_by_name)
    selected_names = FRONT_SERVO_NAMES + (REAR_SERVO_NAMES if args.rear else ())
    selected_slots = [slots_by_name[name] for name in selected_names]
    servo_channel_config, servo_drive_config, servo_drive_controller = load_servo_drive_classes()

    with servo_drive_controller(
        config=build_config(selected_slots, servo_channel_config, servo_drive_config)
    ) as controller:
        try:
            run_motion(controller, args)
        except KeyboardInterrupt:
            print("\ninterrupted")
        finally:
            if args.home_on_exit:
                print("returning front servos home")
                for slot in selected_slots:
                    controller.set_angle(slot.name, slot.home_angle)


if __name__ == "__main__":
    main()
