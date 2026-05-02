#!/usr/bin/env python3
import os
import subprocess
from pathlib import Path


SERIAL_DEVICES = (
    "/dev/ttyTHS0",
    "/dev/ttyTHS1",
    "/dev/ttyTHS2",
    "/dev/ttyS0",
    "/dev/ttyS1",
    "/dev/ttyS2",
    "/dev/ttyS3",
)


def print_section(title: str):
    print()
    print(f"## {title}")


def run(args: list[str]):
    try:
        result = subprocess.run(args, check=False, text=True, capture_output=True)
    except FileNotFoundError:
        print(f"$ {' '.join(args)}")
        print("command not found")
        return

    print(f"$ {' '.join(args)}")
    if result.stdout.strip():
        print(result.stdout.rstrip())
    if result.stderr.strip():
        print(result.stderr.rstrip())
    if result.returncode:
        print(f"exit={result.returncode}")


def print_file(path: str):
    print(f"$ cat {path}")
    try:
        content = Path(path).read_text(errors="replace").strip()
    except FileNotFoundError:
        print("not found")
        return
    except PermissionError as exc:
        print(f"permission denied: {exc}")
        return
    print(content or "(empty)")


def print_serial_devices():
    for device in SERIAL_DEVICES:
        path = Path(device)
        if path.exists():
            stat = path.stat()
            print(f"{device}: mode={oct(stat.st_mode & 0o777)} uid={stat.st_uid} gid={stat.st_gid}")
        else:
            print(f"{device}: missing")


def print_device_tree_aliases():
    aliases = Path("/proc/device-tree/aliases")
    if not aliases.exists():
        print("/proc/device-tree/aliases: not found")
        return

    for alias in sorted(aliases.glob("serial*")):
        try:
            raw = alias.read_bytes().rstrip(b"\x00")
        except OSError as exc:
            print(f"{alias.name}: read failed: {exc}")
            continue
        print(f"{alias.name}: {raw.decode(errors='replace')}")


def print_extlinux():
    for path in (
        "/boot/extlinux/extlinux.conf",
        "/boot/firmware/extlinux/extlinux.conf",
    ):
        if Path(path).exists():
            print_file(path)
            return
    print("extlinux.conf not found in common Jetson locations")


def print_debugfs_hint():
    debug_root = Path("/sys/kernel/debug")
    if not debug_root.exists():
        print("/sys/kernel/debug not found")
        return
    if not os.access(debug_root, os.R_OK):
        print("/sys/kernel/debug is not readable as this user.")
        print("Try: sudo python jetson/tests/manual/gps/jetson_uart_diagnostics.py")
        return

    pinctrl_files = sorted(debug_root.glob("pinctrl/*/pinmux-pins"))
    if not pinctrl_files:
        print("No pinctrl pinmux-pins files found under /sys/kernel/debug.")
        return

    for path in pinctrl_files:
        print(f"$ grep -i -E 'uart|tx|rx|pinmux' {path}")
        try:
            lines = path.read_text(errors="replace").splitlines()
        except OSError as exc:
            print(f"read failed: {exc}")
            continue
        matches = [line for line in lines if any(token in line.lower() for token in ("uart", "tx", "rx"))]
        for line in matches[:80]:
            print(line)
        if len(matches) > 80:
            print(f"... {len(matches) - 80} more matching lines")


def main() -> int:
    print_section("Serial Device Nodes")
    print_serial_devices()

    print_section("Groups")
    run(["id"])

    print_section("Kernel Cmdline")
    print_file("/proc/cmdline")

    print_section("Device Tree Serial Aliases")
    print_device_tree_aliases()

    print_section("Kernel Serial Messages")
    run(["dmesg", "--color=never"])

    print_section("Extlinux")
    print_extlinux()

    print_section("Debugfs Pinmux Hints")
    print_debugfs_hint()

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
