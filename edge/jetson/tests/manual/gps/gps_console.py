import argparse
import os
import sys
import time

# Allow direct script execution from anywhere.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

try:
    from jetson.libs.control import GPSConfig, GPSDriver
    from jetson.libs.control.drivers.gps import DEPENDENCY_INSTALL_STEPS
except ModuleNotFoundError as exc:
    raise


def parse_args():
    parser = argparse.ArgumentParser(description="Read lightweight GPS status from gpsd.")
    parser.add_argument("--host", default="127.0.0.1", help="gpsd host")
    parser.add_argument("--port", type=int, default=2947, help="gpsd port")
    parser.add_argument("--rate", type=float, default=1.0, help="Print rate in Hz")
    parser.add_argument("--timeout", type=float, default=5.0, help="gpsd read timeout in seconds")
    parser.add_argument("--show-raw", action="store_true", help="Also print the raw gpsd TPV payload")
    return parser.parse_args()


def format_float(value: float | None, digits: int = 6) -> str:
    if value is None:
        return "-"
    return f"{value:.{digits}f}"


def format_fix(value: int | None) -> str:
    if value in (None, 0):
        return "no-fix"
    if value == 2:
        return "2d"
    if value == 3:
        return "3d"
    return str(value)


def print_dependency_error(exc: Exception):
    print(f"missing dependency: {exc}")
    print()
    print("install steps:")
    for step in DEPENDENCY_INSTALL_STEPS:
        print(f"  {step}")


def main() -> int:
    args = parse_args()
    interval = 1.0 / max(args.rate, 0.1)
    config = GPSConfig(host=args.host, port=args.port, timeout=args.timeout)

    try:
        with GPSDriver(config=config) as driver:
            print(f"connected to gpsd host={args.host} port={args.port}")
            waiting_notice_shown = False

            while True:
                try:
                    sample = driver.read_sample()
                except TimeoutError:
                    if not waiting_notice_shown:
                        print("waiting for gpsd data...")
                        waiting_notice_shown = True
                    time.sleep(interval)
                    continue

                waiting_notice_shown = False
                stamp = time.strftime("%H:%M:%S")
                parts = [
                    f"[{stamp}]",
                    f"fix={format_fix(sample.fix_quality)}",
                    f"lat={format_float(sample.latitude)}",
                    f"lon={format_float(sample.longitude)}",
                ]
                if sample.satellites is not None:
                    parts.append(f"sats_used={sample.satellites}")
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
                print(" ".join(parts))
                if args.show_raw:
                    print(f"raw={sample.raw}")
                time.sleep(interval)
    except ModuleNotFoundError as exc:
        print_dependency_error(exc)
        return 1
    except KeyboardInterrupt:
        print("stopped by user")
    except (ConnectionError, OSError) as exc:
        print(f"gpsd read failed: {exc}")
        print("check that gpsd is running and the receiver is registered in gpsd")
        return 1

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
