import argparse
import os
import sys
import time

# Allow direct script execution from anywhere.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

from jetson.configs.hardware.pins import HARDWARE_PINS

try:
    from jetson.libs.control import BNO085Config, BNO085Driver
    from jetson.libs.control.drivers.bno085 import DEPENDENCY_INSTALL_STEPS
except ModuleNotFoundError as exc:
    if exc.name == "board":
        raise SystemExit(
            "Missing Python package 'board'. Run this app with the project virtualenv, for example:\n"
            "  source .venv/bin/activate\n"
            "  python jetson/tests/manual/imu/imu_console.py"
        ) from exc
    raise


def parse_int(value: str) -> int:
    return int(value, 0)


def parse_args():
    imu = HARDWARE_PINS.imu
    parser = argparse.ArgumentParser(description="Read live values from the BNO085 IMU.")
    parser.add_argument("--interface", choices=("i2c", "uart"), default=imu.interface)
    parser.add_argument("--bus", type=int, default=imu.linux_bus, help=f"I2C bus number (default: {imu.linux_bus})")
    parser.add_argument(
        "--address",
        type=parse_int,
        default=imu.i2c_address,
        help=f"I2C address, e.g. 0x4A or 0x4B (default: 0x{imu.i2c_address:02X})",
    )
    parser.add_argument("--uart-port", default="/dev/ttyTHS1", help="UART port for UART mode")
    parser.add_argument("--baud", type=int, default=3000000, help="UART baud rate for UART mode")
    parser.add_argument("--rate", type=float, default=5.0, help="Print rate in Hz")
    return parser.parse_args()


def format_vec(name: str, value) -> str:
    if value is None:
        return f"{name}=None"
    return f"{name}=({value[0]: .4f}, {value[1]: .4f}, {value[2]: .4f})"


def format_quat(value) -> str:
    if value is None:
        return "quat=None"
    return (
        "quat=("
        f"{value[0]: .4f}, {value[1]: .4f}, {value[2]: .4f}, {value[3]: .4f}"
        ")"
    )


def print_dependency_error(exc: Exception):
    print(f"missing dependency: {exc}")
    print()
    print("install steps:")
    for step in DEPENDENCY_INSTALL_STEPS:
        print(f"  {step}")


def main() -> int:
    args = parse_args()
    config = BNO085Config(
        interface=args.interface,
        bus=args.bus,
        address=args.address,
        uart_port=args.uart_port,
        baud=args.baud,
    )
    interval = 1.0 / max(args.rate, 0.1)

    try:
        with BNO085Driver(config=config) as driver:
            if args.interface == "i2c":
                print(f"opened BNO085 over I2C bus={args.bus} address={hex(args.address)}")
            else:
                print(f"opened BNO085 over UART port={args.uart_port} baud={args.baud}")

            while True:
                sample = driver.read_sample()
                stamp = time.strftime("%H:%M:%S")
                print(
                    f"[{stamp}] "
                    f"{format_vec('accel', sample.acceleration)} "
                    f"{format_vec('gyro', sample.gyro)} "
                    f"{format_vec('mag', sample.magnetic)} "
                    f"{format_quat(sample.quaternion)}"
                )
                time.sleep(interval)
    except ModuleNotFoundError as exc:
        print_dependency_error(exc)
        return 1
    except KeyboardInterrupt:
        print("stopped by user")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
