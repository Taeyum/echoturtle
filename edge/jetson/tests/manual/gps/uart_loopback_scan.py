#!/usr/bin/env python3
import argparse
import time
from pathlib import Path

import serial


DEFAULT_PATTERNS = (
    b"$GPTXT,LOOPBACK*00\r\n",
    b"jetson-uart-loopback-0123456789\r\n",
)
DEFAULT_BAUDRATES = (9600,)
DEFAULT_PORT_GLOBS = ("/dev/ttyTHS*",)
EXTRA_PORT_GLOBS = ("/dev/ttyS*",)


def discover_ports(include_ttys: bool) -> list[str]:
    ports = []
    patterns = DEFAULT_PORT_GLOBS + (EXTRA_PORT_GLOBS if include_ttys else ())
    for pattern in patterns:
        ports.extend(str(path) for path in Path("/").glob(pattern.lstrip("/")))
    return sorted(set(ports), key=port_sort_key)


def port_sort_key(port: str) -> tuple[int, str]:
    if "/ttyTHS" in port:
        return (0, port)
    if "/ttyS" in port:
        return (1, port)
    return (2, port)


def format_bytes(data: bytes, limit: int = 96) -> str:
    shown = " ".join(f"{byte:02X}" for byte in data[:limit])
    if len(data) > limit:
        shown = f"{shown} ... ({len(data)} bytes total)"
    return shown


def try_loopback(port: str, baudrate: int, timeout: float, settle: float) -> tuple[bool, str]:
    try:
        with serial.Serial(port, baudrate=baudrate, timeout=timeout, write_timeout=timeout) as uart:
            uart.rts = False
            uart.dtr = False
            uart.reset_input_buffer()
            uart.reset_output_buffer()
            time.sleep(settle)

            for pattern in DEFAULT_PATTERNS:
                uart.reset_input_buffer()
                uart.write(pattern)
                uart.flush()
                deadline = time.monotonic() + timeout
                received = bytearray()

                while time.monotonic() < deadline and len(received) < len(pattern):
                    chunk = uart.read(len(pattern) - len(received))
                    if chunk:
                        received.extend(chunk)

                if bytes(received) == pattern:
                    return True, f"received exact echo: {pattern.decode('ascii').strip()}"

            return False, f"last read len={len(received)} hex={format_bytes(bytes(received))}"
    except serial.SerialException as exc:
        return False, f"open/read failed: {exc}"
    except OSError as exc:
        return False, f"os error: {exc}"


def parse_csv_ints(value: str) -> tuple[int, ...]:
    return tuple(int(item.strip()) for item in value.split(",") if item.strip())


def parse_args():
    parser = argparse.ArgumentParser(
        description="Scan Jetson UART devices for a physical TX/RX loopback."
    )
    parser.add_argument(
        "-p",
        "--ports",
        nargs="+",
        help="Ports to test. Default: all /dev/ttyTHS* devices",
    )
    parser.add_argument(
        "-b",
        "--baudrates",
        type=parse_csv_ints,
        default=DEFAULT_BAUDRATES,
        help="Comma-separated baudrates. Default: 9600",
    )
    parser.add_argument(
        "--all-baud",
        action="store_true",
        help="Scan 9600,19200,38400,57600,115200 instead of only 9600",
    )
    parser.add_argument(
        "--include-ttys",
        action="store_true",
        help="Also scan /dev/ttyS* devices, which may be inactive placeholders on Jetson",
    )
    parser.add_argument("--timeout", type=float, default=0.25)
    parser.add_argument("--settle", type=float, default=0.05)
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    ports = args.ports or discover_ports(args.include_ttys)
    baudrates = (9600, 19200, 38400, 57600, 115200) if args.all_baud else args.baudrates
    if not ports:
        print("No UART ports found.")
        return 1

    print("UART loopback scan")
    print("Physical setup: disconnect GPS, then jumper Jetson pin 8 TX to pin 10 RX.")
    print()

    passes = []
    try:
        for port in ports:
            for baudrate in baudrates:
                ok, detail = try_loopback(port, baudrate, args.timeout, args.settle)
                status = "PASS" if ok else "fail"
                print(f"{status:4} port={port:<12} baud={baudrate:<6} {detail}")
                if ok:
                    passes.append((port, baudrate))
    except KeyboardInterrupt:
        print("\nStopped by user.")
        return 130

    print()
    if passes:
        print("Loopback candidates:")
        for port, baudrate in passes:
            print(f"  {port} @ {baudrate}")
        return 0

    print("No loopback echo detected on the tested ports.")
    print("Check the physical jumper, Jetson-IO pinmux, and whether pins 8/10 map to another UART.")
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
