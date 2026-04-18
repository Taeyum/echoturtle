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
        DEFAULT_PWM_FREQUENCY,
        MDD10AConfig,
        MDD10AController,
        MotorChannelConfig,
        ServoChannelConfig,
        ServoDriveConfig,
        ServoDriveController,
    )
except ModuleNotFoundError as exc:
    if exc.name == "board":
        raise SystemExit(
            "Missing Python package 'board'. Run this script with the virtualenv interpreter, for example:\n"
            "  sudo .venv/bin/python jetson/tests/manual/motor_servo/combined_test.py"
        ) from exc
    raise


DEFAULT_PWM1_PIN = HARDWARE_PINS.mdd10a.left_pwm_pin
DEFAULT_DIR1_PIN = HARDWARE_PINS.mdd10a.left_dir_pin
DEFAULT_PWM2_PIN = HARDWARE_PINS.mdd10a.right_pwm_pin
DEFAULT_DIR2_PIN = HARDWARE_PINS.mdd10a.right_dir_pin
DEFAULT_SERVO = HARDWARE_PINS.servos.neck_pan


def parse_args():
    parser = argparse.ArgumentParser(
        description="Run DC motor and servo manual tests together."
    )
    parser.add_argument("--pwm1-pin", type=int, default=DEFAULT_PWM1_PIN)
    parser.add_argument("--dir1-pin", type=int, default=DEFAULT_DIR1_PIN)
    parser.add_argument("--pwm2-pin", type=int, default=DEFAULT_PWM2_PIN)
    parser.add_argument("--dir2-pin", type=int, default=DEFAULT_DIR2_PIN)
    parser.add_argument(
        "--disable-channel2",
        action="store_true",
        help="Only test DC motor channel 1",
    )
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
    parser.add_argument(
        "--step-seconds",
        type=float,
        default=2.0,
        help="Seconds to hold each DC motor duty value (default: 2.0)",
    )
    parser.add_argument(
        "--stop-seconds",
        type=float,
        default=1.0,
        help="Seconds to wait after setting DC motor duty to 0 (default: 1.0)",
    )
    parser.add_argument(
        "--settle-seconds",
        type=float,
        default=0.2,
        help="Seconds to wait after changing DC motor direction (default: 0.2)",
    )
    parser.add_argument(
        "--reverse-too",
        action="store_true",
        default=True,
        help="Also test reverse direction after the forward pass (default: enabled)",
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
    parser.add_argument(
        "--servo-name",
        default=DEFAULT_SERVO.name,
        help=f"Logical servo name (default: {DEFAULT_SERVO.name})",
    )
    parser.add_argument(
        "--servo-channel",
        type=int,
        default=DEFAULT_SERVO.channel,
        help=f"PCA9685 channel for the servo (default: {DEFAULT_SERVO.channel})",
    )
    parser.add_argument(
        "--servo-angles",
        type=str,
        default="90,180,0",
        help="Comma-separated servo angle sequence (default: 90,180,0)",
    )
    parser.add_argument(
        "--servo-step-seconds",
        type=float,
        default=2.0,
        help="Seconds to hold each servo angle (default: 2.0)",
    )
    parser.add_argument(
        "--servo-min-duty",
        type=int,
        default=DEFAULT_SERVO.min_duty_cycle,
        help=f"Servo minimum duty cycle for min angle (default: {DEFAULT_SERVO.min_duty_cycle})",
    )
    parser.add_argument(
        "--servo-max-duty",
        type=int,
        default=DEFAULT_SERVO.max_duty_cycle,
        help=f"Servo maximum duty cycle for max angle (default: {DEFAULT_SERVO.max_duty_cycle})",
    )
    parser.add_argument(
        "--servo-min-angle",
        type=float,
        default=DEFAULT_SERVO.min_angle,
        help=f"Servo minimum angle (default: {DEFAULT_SERVO.min_angle:g})",
    )
    parser.add_argument(
        "--servo-max-angle",
        type=float,
        default=DEFAULT_SERVO.max_angle,
        help=f"Servo maximum angle (default: {DEFAULT_SERVO.max_angle:g})",
    )
    parser.add_argument(
        "--servo-home-angle",
        type=float,
        default=DEFAULT_SERVO.home_angle,
        help=f"Servo home angle (default: {DEFAULT_SERVO.home_angle:g})",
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


def level_from_name(name):
    return name == "high"


def duty_to_speed(dir_is_forward, duty):
    speed = duty / 100.0
    return speed if dir_is_forward else -speed


def sleep_until_stopped(stop_event, seconds):
    return stop_event.wait(timeout=max(0.0, seconds))


def run_direction(
    channel_name,
    dir_name,
    dir_is_forward,
    duties,
    apply_speed,
    step_seconds,
    stop_seconds,
    settle_seconds,
):
    print(f"{channel_name} {dir_name}: speed_sign={'+' if dir_is_forward else '-'}")
    time.sleep(settle_seconds)

    for duty in duties:
        print(f"{channel_name} {dir_name}: duty={duty:.1f}%")
        apply_speed(duty_to_speed(dir_is_forward, duty))
        time.sleep(step_seconds)

    print(f"{channel_name} {dir_name}: stop")
    apply_speed(0.0)
    time.sleep(stop_seconds)


def run_channel(
    channel_name,
    apply_speed,
    duties,
    frequency,
    step_seconds,
    stop_seconds,
    settle_seconds,
    reverse_too,
):
    print(f"Starting {channel_name}: frequency={frequency}Hz, duties={duties}")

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


def servo_worker(controller, servo_name, servo_angles, step_seconds, stop_event):
    # Keep the servo loop independently from the DC motor sequence so both actuators move together.
    while not stop_event.is_set():
        for angle in servo_angles:
            if stop_event.is_set():
                return
            print(f"{servo_name}: angle={angle:.1f}")
            controller.set_angle(servo_name, angle)
            if sleep_until_stopped(stop_event, step_seconds):
                return


def main():
    args = parse_args()
    duties = parse_float_list(args.duties, "duty cycle", minimum=0.0, maximum=100.0)
    servo_angles = parse_float_list(
        args.servo_angles,
        "servo angle",
        minimum=args.servo_min_angle,
        maximum=args.servo_max_angle,
    )

    motor_controller = MDD10AController(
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
    servo_controller = ServoDriveController(
        config=ServoDriveConfig(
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
        )
    )
    stop_event = threading.Event()
    worker = None

    try:
        motor_controller.setup()
        servo_controller.setup()
        servo_controller.move_all_home()

        worker = threading.Thread(
            target=servo_worker,
            args=(
                servo_controller,
                args.servo_name,
                servo_angles,
                args.servo_step_seconds,
                stop_event,
            ),
            daemon=True,
        )
        worker.start()

        run_channel(
            "channel1",
            lambda speed: motor_controller.set_motor_speeds(speed, 0.0),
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
                lambda speed: motor_controller.set_motor_speeds(0.0, speed),
                duties,
                args.frequency,
                args.step_seconds,
                args.stop_seconds,
                args.settle_seconds,
                not args.forward_only and args.reverse_too,
            )
    finally:
        stop_event.set()
        if worker is not None:
            worker.join(timeout=1.0)
        try:
            servo_controller.disable_all()
        finally:
            servo_controller.cleanup()
            motor_controller.cleanup()
        print("Servo and GPIO cleaned up.")


if __name__ == "__main__":
    main()
