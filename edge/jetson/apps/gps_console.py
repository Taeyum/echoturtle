import argparse
import os
import sys
import time

# Allow direct script execution from anywhere.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../.."))

from jetson.configs.hardware.pins import HARDWARE_PINS

try:
    from jetson.libs.control import GPSConfig, GPSDriver
    from jetson.libs.control.drivers.gps import DEPENDENCY_INSTALL_STEPS
except ModuleNotFoundError as exc:
    if exc.name == "serial":
        raise SystemExit(
            "Missing Python package 'pyserial'. Run this app with the project virtualenv, for example:\n"
            "  source .venv/bin/activate\n"
            "  python jetson/apps/gps_console.py"
        ) from exc
    raise


def parse_args():
    gps = HARDWARE_PINS.gps
    parser = argparse.ArgumentParser(description="Read live NMEA GPS values from a UART module.")
    parser.add_argument("--port", default=gps.uart_port, help=f"UART port (default: {gps.uart_port})")
    parser.add_argument("--baud", type=int, default=gps.baud, help=f"UART baud rate (default: {gps.baud})")
    parser.add_argument(
        "--timeout",
        type=float,
        default=1.0,
        help="Serial read timeout in seconds",
    )
    parser.add_argument("--rate", type=float, default=2.0, help="Print rate in Hz")
    parser.add_argument("--show-raw", action="store_true", help="Also print the raw NMEA sentence")
    return parser.parse_args()


def format_float(value: float | None, digits: int = 6) -> str:
    if value is None:
        return "None"
    return f"{value:.{digits}f}"


def main() -> int:
    args = parse_args()
    interval = 1.0 / max(args.rate, 0.1)
    config = GPSConfig(port=args.port, baud=args.baud, timeout=args.timeout)

    try:
        with GPSDriver(config=config) as driver:
            print(f"opened GPS over UART port={args.port} baud={args.baud}")
            while True:
                sample = driver.read_sample()
                stamp = time.strftime("%H:%M:%S")
                parts = [
                    f"[{stamp}]",
                    f"type={sample.sentence_type}",
                    f"lat={format_float(sample.latitude)}",
                    f"lon={format_float(sample.longitude)}",
                ]
                if sample.fix_quality is not None:
                    parts.append(f"fix={sample.fix_quality}")
                if sample.satellites is not None:
                    parts.append(f"sats={sample.satellites}")
                if sample.hdop is not None:
                    parts.append(f"hdop={sample.hdop:.1f}")
                if sample.altitude_m is not None:
                    parts.append(f"alt_m={sample.altitude_m:.1f}")
                if sample.speed_kph is not None:
                    parts.append(f"speed_kph={sample.speed_kph:.2f}")
                if sample.course_deg is not None:
                    parts.append(f"course_deg={sample.course_deg:.1f}")
                if sample.time_utc is not None:
                    parts.append(f"utc={sample.time_utc}")
                if sample.date_utc is not None:
                    parts.append(f"date={sample.date_utc}")
                print(" ".join(parts))
                if args.show_raw:
                    print(f"raw={sample.raw}")
                time.sleep(interval)
    except ModuleNotFoundError as exc:
        print_dependency_error(exc)
        return 1
    except TimeoutError as exc:
        print(exc)
        return 1
    except KeyboardInterrupt:
        print("stopped by user")

    return 0


def print_dependency_error(exc: Exception):
    print(f"missing dependency: {exc}")
    print()
    print("install steps:")
    for step in DEPENDENCY_INSTALL_STEPS:
        print(f"  {step}")


if __name__ == "__main__":
    raise SystemExit(main())
