#!/usr/bin/env python3
"""Keyboard teleoperation wrapper for Duri through geometry_msgs/Twist."""

import sys
from pathlib import Path


def _has_arg(name: str) -> bool:
    prefix = f"{name}="
    return any(arg == name or arg.startswith(prefix) for arg in sys.argv[1:])


def main() -> int:
    script_dir = Path(__file__).resolve().parent
    sys.path.insert(0, str(script_dir))

    if not _has_arg("--node-name"):
        sys.argv.extend(["--node-name", "duri_keyboard_teleop"])
    if not _has_arg("--cmd-vel-topic"):
        sys.argv.extend(["--cmd-vel-topic", "/cmd_vel"])

    from teleop_mari_keyboard import main as teleop_main

    return teleop_main()


if __name__ == "__main__":
    raise SystemExit(main())
