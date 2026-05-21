#!/usr/bin/env python3
import argparse
import sys
from datetime import datetime
from pathlib import Path

import pynmea2
import serial


DEFAULT_PORTS = (
    "/dev/ttyTHS1",
    "/dev/ttyTHS0",
    "/dev/ttyS0",
    "/dev/ttyUSB0",
    "/dev/ttyACM0",
)

SCAN_BAUDRATES = (4800, 9600, 19200, 38400, 57600, 115200)


def open_serial(port_name: str | None, baudrate: int, timeout: float):
    if port_name:
        return serial.Serial(port_name, baudrate=baudrate, timeout=timeout)

    errors = []
    for candidate in DEFAULT_PORTS:
        try:
            gps = serial.Serial(candidate, baudrate=baudrate, timeout=timeout)
            print(f"opened GPS serial port: {candidate}")
            return gps
        except serial.SerialException as exc:
            errors.append(f"{candidate}: {exc}")

    raise serial.SerialException(
        "could not open any default GPS serial port\n  " + "\n  ".join(errors)
    )


def configure_uart(gps):
    gps.reset_input_buffer()
    gps.rts = False
    gps.dtr = False


def visible_serial_devices() -> list[str]:
    devices = []
    for pattern in ("ttyTHS*", "ttyS*", "ttyUSB*", "ttyACM*"):
        devices.extend(str(path) for path in Path("/dev").glob(pattern))
    return sorted(set(devices))


def print_serial_hints():
    devices = visible_serial_devices()
    if devices:
        print(f"visible serial devices: {', '.join(devices)}", file=sys.stderr)
    else:
        print("no matching /dev serial devices are visible", file=sys.stderr)

    print("Jetson retry checklist:", file=sys.stderr)
    print("  1. Stop gpsd before raw UART testing: sudo systemctl stop gpsd gpsd.socket", file=sys.stderr)
    print("  2. Confirm Jetson-IO exposes pins 8/10 as UART.", file=sys.stderr)
    print("  3. Try the known Pi wiring pattern, with Jetson RX protected at 3.3V logic.", file=sys.stderr)
    print("  4. Run: python jetson/tests/manual/gps/gps_nmea_uart_console.py --raw", file=sys.stderr)


def fmt_lat_lon(msg):
    if not getattr(msg, "latitude", None) or not getattr(msg, "longitude", None):
        return "lat/lon: unavailable"

    lat_dir = getattr(msg, "lat_dir", "")
    lon_dir = getattr(msg, "lon_dir", "")
    return f"lat/lon: {msg.latitude:.6f}{lat_dir}, {msg.longitude:.6f}{lon_dir}"


def handle_gga(msg):
    quality = int(msg.gps_qual or 0)
    if quality == 0:
        return "GGA: no fix yet"

    satellites = msg.num_sats or "?"
    altitude = f"{msg.altitude} {msg.altitude_units}".strip()
    return f"GGA: fix={quality}, sats={satellites}, {fmt_lat_lon(msg)}, alt={altitude}"


def handle_rmc(msg):
    if msg.status != "A":
        return "RMC: navigation data invalid/no fix yet"

    speed_kmh = float(msg.spd_over_grnd or 0) * 1.852
    return f"RMC: {fmt_lat_lon(msg)}, speed={speed_kmh:.2f} km/h"


def format_bytes(data: bytes, limit: int = 96) -> str:
    shown = " ".join(f"{byte:02X}" for byte in data[:limit])
    if len(data) > limit:
        shown = f"{shown} ... ({len(data)} bytes total)"
    return shown


def byte_summary(data: bytes) -> str:
    if not data:
        return "len=0"
    nul_count = data.count(0)
    return f"len={len(data)} nul={nul_count} nul_ratio={nul_count / len(data):.2f}"


def decode_line(data: bytes) -> str:
    return data.decode("ascii", errors="replace").strip()


def scan_baudrates(port_name: str | None, timeout: float, sample_lines: int) -> int:
    for baudrate in SCAN_BAUDRATES:
        print(f"\n--- baud={baudrate} ---")
        try:
            gps = open_serial(port_name, baudrate, timeout)
        except serial.SerialException as exc:
            print(f"open failed: {exc}")
            continue

        try:
            configure_uart(gps)
            for _ in range(sample_lines):
                data = gps.readline()
                line = decode_line(data)
                if line:
                    print(f"TEXT: {line}")
                    print(f"HEX:  {format_bytes(data)}")
                    print(f"INFO: {byte_summary(data)}")
                else:
                    print("waiting for data...")
        finally:
            gps.close()

    return 0


def read_chunks(args) -> int:
    try:
        gps = open_serial(args.port, args.baudrate, args.timeout)
    except serial.SerialException as exc:
        print(f"serial open failed: {exc}", file=sys.stderr)
        print_serial_hints()
        return 1

    configure_uart(gps)
    print("GPS raw UART chunk test started. Press Ctrl+C to stop.")
    print(f"Reading up to {args.chunk_size} byte(s) at a time without waiting for NMEA lines.")

    try:
        while True:
            data = gps.read(args.chunk_size)
            if not data:
                print(f"{datetime.now().strftime('%H:%M:%S')} waiting for bytes...")
                continue
            print(f"TEXT: {decode_line(data)}")
            print(f"HEX:  {format_bytes(data)}")
            print(f"INFO: {byte_summary(data)}")
    except KeyboardInterrupt:
        print("\nGPS raw UART chunk test stopped.")
    finally:
        gps.close()

    return 0


def parse_args():
    parser = argparse.ArgumentParser(description="Read raw NMEA from a UART GPS module.")
    parser.add_argument(
        "-p",
        "--port",
        help="Serial port. Default: try /dev/ttyTHS1, /dev/ttyTHS0, /dev/ttyS0, /dev/ttyUSB0, /dev/ttyACM0",
    )
    parser.add_argument("-b", "--baudrate", type=int, default=9600)
    parser.add_argument("--timeout", type=float, default=1.0)
    parser.add_argument("--raw", action="store_true", help="Print every raw NMEA sentence")
    parser.add_argument("--hex", action="store_true", help="Print raw bytes as hex")
    parser.add_argument(
        "--chunks",
        action="store_true",
        help="Read raw byte chunks instead of waiting for line endings",
    )
    parser.add_argument("--chunk-size", type=int, default=64)
    parser.add_argument(
        "--scan-baud",
        action="store_true",
        help="Try common GPS baud rates and print a few raw samples from each",
    )
    parser.add_argument("--scan-lines", type=int, default=5, help="Samples per baudrate scan")
    return parser.parse_args()


def main() -> int:
    args = parse_args()

    if args.scan_baud:
        return scan_baudrates(args.port, args.timeout, args.scan_lines)
    if args.chunks:
        return read_chunks(args)

    try:
        gps = open_serial(args.port, args.baudrate, args.timeout)
    except serial.SerialException as exc:
        print(f"serial open failed: {exc}", file=sys.stderr)
        print_serial_hints()
        return 1

    configure_uart(gps)
    print("GPS raw UART test started. Press Ctrl+C to stop.")
    print("This bypasses gpsd so the UART electrical path can be checked first.")

    try:
        while True:
            data = gps.readline()
            line = decode_line(data)
            if not line:
                print(f"{datetime.now().strftime('%H:%M:%S')} waiting for NMEA data...")
                continue

            if args.raw:
                print(f"RAW: {line}")
            if args.hex:
                print(f"HEX: {format_bytes(data)}")
                print(f"INFO: {byte_summary(data)}")

            if not line.startswith("$"):
                continue

            try:
                msg = pynmea2.parse(line)
            except pynmea2.ParseError as exc:
                print(f"parse error: {exc}")
                continue

            sentence_type = getattr(msg, "sentence_type", "")
            if sentence_type == "GGA":
                print(handle_gga(msg))
            elif sentence_type == "RMC":
                print(handle_rmc(msg))
    except KeyboardInterrupt:
        print("\nGPS raw UART test stopped.")
    finally:
        gps.close()

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
