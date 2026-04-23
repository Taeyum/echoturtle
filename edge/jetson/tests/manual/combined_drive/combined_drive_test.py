import argparse
import os
import sys
import threading
import time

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
            "  sudo .venv/bin/python jetson/tests/manual/combined_drive/combined_drive_test.py"
        ) from exc
    raise


DEFAULT_PWM1_PIN = HARDWARE_PINS.mdd10a.left_pwm_pin
DEFAULT_DIR1_PIN = HARDWARE_PINS.mdd10a.left_dir_pin
DEFAULT_PWM2_PIN = HARDWARE_PINS.mdd10a.right_pwm_pin
DEFAULT_DIR2_PIN = HARDWARE_PINS.mdd10a.right_dir_pin
DEFAULT_SERVO = HARDWARE_PINS.servos.neck_pan


def parse_args():
    parser = argparse.ArgumentParser(
        description="Test the combined DC motor + servo abstraction."
    )
    parser.add_argument("--pwm1-pin", type=int, default=DEFAULT_PWM1_PIN)
    parser.add_argument("--dir1-pin", type=int, default=DEFAULT_DIR1_PIN)
    parser.add_argument("--pwm2-pin", type=int, default=DEFAULT_PWM2_PIN)
    parser.add_argument("--dir2-pin", type=int, default=DEFAULT_DIR2_PIN)
    parser.add_argument("--disable-channel2", action="store_true", help="Only test DC motor channel 1")
    parser.add_argument(
        "--frequency",
        type=int,
        default=DEFAULT_PWM_FREQUENCY,
        help=f"DC motor PWM frequency in Hz (default: {DEFAULT_PWM_FREQUENCY})",
    )
    parser.add_argument(
        "--duties",
        type=str,
        default="10,50,100",
        help="Comma-separated DC motor duty cycle list in percent (default: 10,50,100)",
    )
    parser.add_argument("--step-seconds", type=float, default=2.0)
    parser.add_argument("--stop-seconds", type=float, default=1.0)
    parser.add_argument("--settle-seconds", type=float, default=0.2)
    parser.add_argument("--forward-only", action="store_true", help="Skip the reverse-direction pass")
    parser.add_argument("--forward1-value", choices=["high", "low"], default="high")
    parser.add_argument("--forward2-value", choices=["high", "low"], default="high")
    parser.add_argument("--servo-name", default=DEFAULT_SERVO.name)
    parser.add_argument("--servo-channel", type=int, default=DEFAULT_SERVO.channel)
    parser.add_argument("--servo-angles", type=str, default="90,180,0")
    parser.add_argument("--servo-step-seconds", type=float, default=2.0)
    parser.add_argument("--servo-min-duty", type=int, default=DEFAULT_SERVO.min_duty_cycle)
    parser.add_argument("--servo-max-duty", type=int, default=DEFAULT_SERVO.max_duty_cycle)
    parser.add_argument("--servo-min-angle", type=float, default=DEFAULT_SERVO.min_angle)
    parser.add_argument("--servo-max-angle", type=float, default=DEFAULT_SERVO.max_angle)
    parser.add_argument("--servo-home-angle", type=float, default=DEFAULT_SERVO.home_angle)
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


def duty_to_speed(dir_is_forward, duty):
    speed = duty / 100.0
    return speed if dir_is_forward else -speed


def run_direction(robot, channel_name, dir_name, left_speed, right_speed, duties, step_seconds, stop_seconds, settle_seconds):
    print(f"{channel_name} {dir_name}")
    time.sleep(settle_seconds)

    for duty in duties:
        current_left = duty_to_speed(left_speed >= 0.0, duty) if left_speed != 0.0 else 0.0
        current_right = duty_to_speed(right_speed >= 0.0, duty) if right_speed != 0.0 else 0.0
        print(f"{channel_name} {dir_name}: left={current_left:.2f}, right={current_right:.2f}")
        robot.set_motor_speeds(current_left, current_right)
        time.sleep(step_seconds)

    print(f"{channel_name} {dir_name}: stop")
    robot.stop_motors()
    time.sleep(stop_seconds)


def sleep_until_stopped(stop_event, seconds):
    return stop_event.wait(timeout=max(0.0, seconds))


def run_dc_motor_sequence(robot, duties, step_seconds, stop_seconds, settle_seconds, reverse_too, disable_channel2):
    run_direction(robot, "channel1", "forward", 1.0, 0.0, duties, step_seconds, stop_seconds, settle_seconds)
    if reverse_too:
        run_direction(robot, "channel1", "reverse", -1.0, 0.0, duties, step_seconds, stop_seconds, settle_seconds)

    if disable_channel2:
        return

    run_direction(robot, "channel2", "forward", 0.0, 1.0, duties, step_seconds, stop_seconds, settle_seconds)
    if reverse_too:
        run_direction(robot, "channel2", "reverse", 0.0, -1.0, duties, step_seconds, stop_seconds, settle_seconds)


def servo_worker(robot, servo_name, servo_angles, step_seconds, stop_event):
    while not stop_event.is_set():
        for angle in servo_angles:
            if stop_event.is_set():
                return
            print(f"{servo_name}: angle={angle:.1f}")
            robot.set_servo_angle(servo_name, angle)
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
                args.servo_name: ServoChannelConfig(
                    channel=args.servo_channel,
                    min_duty_cycle=args.servo_min_duty,
                    max_duty_cycle=args.servo_max_duty,
                    min_angle=args.servo_min_angle,
                    max_angle=args.servo_max_angle,
                    home_angle=args.servo_home_angle,
                )
            }
        ),
    )


def main():
    args = parse_args()
    duties = parse_float_list(args.duties, "duty cycle", minimum=0.0, maximum=100.0)
    servo_angles = parse_float_list(
        args.servo_angles,
        "servo angle",
        minimum=args.servo_min_angle,
        maximum=args.servo_max_angle,
    )
    stop_event = threading.Event()

    with CombinedDriveController(config=build_config(args)) as robot:
        robot.home_servos()
        worker = threading.Thread(
            target=servo_worker,
            args=(robot, args.servo_name, servo_angles, args.servo_step_seconds, stop_event),
            daemon=True,
        )
        worker.start()
        try:
            run_dc_motor_sequence(
                robot,
                duties,
                args.step_seconds,
                args.stop_seconds,
                args.settle_seconds,
                not args.forward_only,
                args.disable_channel2,
            )
        finally:
            stop_event.set()
            worker.join(timeout=1.0)


if __name__ == "__main__":
    main()
