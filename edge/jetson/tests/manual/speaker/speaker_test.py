"""Check the configured Bluetooth speaker and connect it when needed."""

from __future__ import annotations

import argparse
import os
from pathlib import Path
import subprocess
import sys

# Allow direct script execution from anywhere, including `sudo .../python path/to/script.py`.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

from jetson.libs.config import DEFAULT_ROBOT_SELECTOR_PATH, load_robot_config
from jetson.libs.control import BluetoothSpeakerConfig, BluetoothSpeakerDriver


JETSON_ROOT = Path(__file__).resolve().parents[3]
DEFAULT_SOUND_PATH = "correct/correct.wav"


def main() -> int:
    parser = argparse.ArgumentParser(description="Check and connect a Bluetooth speaker by MAC address.")
    parser.add_argument(
        "--config",
        default=str(DEFAULT_ROBOT_SELECTOR_PATH),
        help="Robot profile selector YAML or direct robot profile YAML",
    )
    parser.add_argument("--mac", help="Bluetooth speaker MAC address")
    parser.add_argument("--name", help="Bluetooth speaker name")
    parser.add_argument("--pair", action="store_true", help="Run pair before trust/connect")
    parser.add_argument("--disconnect", action="store_true", help="Disconnect instead of connecting")
    parser.add_argument(
        "--skip-pulse-check",
        action="store_true",
        help="Skip PulseAudio recovery before connecting",
    )
    parser.add_argument(
        "--no-default-sink",
        action="store_true",
        help="Do not set the Bluetooth sink as the default output",
    )
    parser.add_argument(
        "--test-sound",
        action="store_true",
        help="Play a test sound after connecting",
    )
    parser.add_argument(
        "--warmup-silence-ms",
        type=int,
        default=None,
        help="Silence duration played before test sound",
    )
    parser.add_argument(
        "--volume-percent",
        type=int,
        default=None,
        help="Speaker sink volume applied after connecting",
    )
    parser.add_argument(
        "--sound-path",
        default=None,
        help="WAV file used by --test-sound",
    )
    args = parser.parse_args()
    robot_config = load_robot_config(args.config)
    speaker_config = robot_config.speaker
    audio_config = robot_config.audio
    sounds_root = _resolve_jetson_path(audio_config.get("sounds_root"), JETSON_ROOT / "configs" / "sounds")
    default_sound_path = sounds_root / DEFAULT_SOUND_PATH
    mac = args.mac or speaker_config.get("device_mac") or ""
    name = args.name or speaker_config.get("device_name") or ""
    warmup_silence_ms = (
        args.warmup_silence_ms
        if args.warmup_silence_ms is not None
        else int(speaker_config.get("warmup_silence_ms", 700))
    )
    volume_percent = (
        args.volume_percent
        if args.volume_percent is not None
        else int(speaker_config.get("volume_percent", 80))
    )

    driver = BluetoothSpeakerDriver(
        BluetoothSpeakerConfig(
            device_mac=mac,
            device_name=name,
            command_timeout_s=float(speaker_config.get("command_timeout_s", 15.0)),
            warmup_silence_ms=warmup_silence_ms,
            volume_percent=volume_percent,
            playback_poll_interval_s=float(audio_config.get("playback_poll_interval_s", 0.03)),
            stop_wait_timeout_s=float(audio_config.get("stop_wait_timeout_s", 0.5)),
            communicate_timeout_s=float(audio_config.get("communicate_timeout_s", 0.2)),
        )
    )

    if args.disconnect:
        driver.disconnect()
    else:
        if not args.skip_pulse_check:
            ensure_pulseaudio()

        status = driver.status()
        if not status.connected:
            driver.ensure_connected(pair=args.pair)

        if not args.no_default_sink:
            driver.set_default_sink()
        driver.unmute()
        driver.set_volume()
        if args.test_sound:
            sound_path = args.sound_path or str(default_sound_path)
            driver.play_test_sound(sound_path)

    status = driver.status()
    print(
        f"{name} {mac}: "
        f"paired={status.paired} trusted={status.trusted} connected={status.connected}"
    )
    print(driver.list_sinks().strip())
    return 0


def ensure_pulseaudio() -> None:
    if _run(["pactl", "info"]).returncode == 0:
        return

    runtime_dir = os.environ.get("XDG_RUNTIME_DIR", f"/run/user/{os.getuid()}")
    pid_path = os.path.join(runtime_dir, "pulse", "pid")
    try:
        os.remove(pid_path)
    except FileNotFoundError:
        pass

    _run(["systemctl", "--user", "reset-failed", "pulseaudio", "pulseaudio.socket"])
    _run(["systemctl", "--user", "start", "pulseaudio.socket"])

    result = _run(["pactl", "info"])
    if result.returncode != 0:
        raise RuntimeError(
            "PulseAudio is not available. Run `pactl info` and check the user service status."
        )


def _run(command: list[str]) -> subprocess.CompletedProcess[str]:
    return subprocess.run(command, check=False, capture_output=True, text=True)


def _resolve_jetson_path(raw_path: object, fallback: Path) -> Path:
    if not raw_path:
        return fallback.resolve()
    candidate = Path(str(raw_path)).expanduser()
    if candidate.is_absolute():
        return candidate.resolve()
    return (JETSON_ROOT / candidate).resolve()


if __name__ == "__main__":
    raise SystemExit(main())
