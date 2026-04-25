"""Bluetooth speaker connection driver using bluetoothctl."""

from __future__ import annotations

import subprocess
import os
import tempfile
import wave
from dataclasses import dataclass


@dataclass(frozen=True)
class BluetoothSpeakerConfig:
    """Bluetooth speaker identity and command timeout."""

    device_mac: str
    device_name: str = ""
    command_timeout_s: float = 15.0
    warmup_silence_ms: int = 700
    volume_percent: int | None = None


@dataclass(frozen=True)
class BluetoothSpeakerStatus:
    """Parsed bluetoothctl device state."""

    paired: bool
    trusted: bool
    connected: bool


class BluetoothSpeakerDriver:
    """Pair, trust, connect, and route audio to a Bluetooth speaker by MAC address."""

    def __init__(self, config: BluetoothSpeakerConfig):
        self.config = config

    def pair(self) -> None:
        result = self._run("pair", self.config.device_mac)
        if result.returncode != 0 and "AlreadyExists" not in _result_text(result):
            raise BluetoothSpeakerError.from_result("pair", result)

    def trust(self) -> None:
        result = self._run("trust", self.config.device_mac)
        if result.returncode != 0:
            raise BluetoothSpeakerError.from_result("trust", result)

    def connect(self) -> None:
        result = self._run("connect", self.config.device_mac)
        if result.returncode != 0:
            raise BluetoothSpeakerError.from_result("connect", result)

    def disconnect(self) -> None:
        result = self._run("disconnect", self.config.device_mac)
        if result.returncode != 0 and "not connected" not in _result_text(result).lower():
            raise BluetoothSpeakerError.from_result("disconnect", result)

    def ensure_connected(self, *, pair: bool = False) -> None:
        if pair:
            self.pair()
        self.trust()
        self.connect()

    def find_sink(self) -> str | None:
        token = self.config.device_mac.replace(":", "_")
        result = self._run_command(["pactl", "list", "short", "sinks"])
        if result.returncode != 0:
            return None

        for line in result.stdout.splitlines():
            columns = line.split()
            if len(columns) >= 2 and token in columns[1]:
                return columns[1]
        return None

    def set_default_sink(self) -> str | None:
        sink = self.find_sink()
        if not sink:
            return None

        result = self._run_command(["pactl", "set-default-sink", sink])
        if result.returncode != 0:
            raise BluetoothSpeakerError.from_result("set default sink", result)
        return sink

    def set_volume(self, volume_percent: int | None = None) -> None:
        volume = self.config.volume_percent if volume_percent is None else volume_percent
        if volume is None:
            return

        sink = self.find_sink()
        if not sink:
            return

        safe_volume = max(0, min(150, int(volume)))
        result = self._run_command(["pactl", "set-sink-volume", sink, f"{safe_volume}%"])
        if result.returncode != 0:
            raise BluetoothSpeakerError.from_result("set volume", result)

    def unmute(self) -> None:
        sink = self.find_sink()
        if not sink:
            return

        result = self._run_command(["pactl", "set-sink-mute", sink, "0"])
        if result.returncode != 0:
            raise BluetoothSpeakerError.from_result("unmute", result)

    def play_silence(self, duration_ms: int | None = None) -> None:
        duration = self.config.warmup_silence_ms if duration_ms is None else duration_ms
        if duration <= 0:
            return

        silence_path = _write_silence_wav(duration)
        try:
            self._play_file(silence_path)
        finally:
            try:
                os.remove(silence_path)
            except FileNotFoundError:
                pass

    def play_test_sound(
        self,
        sound_path: str = "/usr/share/sounds/alsa/Front_Center.wav",
        *,
        warmup: bool = True,
    ) -> None:
        if warmup:
            self.play_silence()
        self._play_file(sound_path)

    def _play_file(self, sound_path: str) -> None:
        sink = self.find_sink()
        command = ["paplay"]
        if sink:
            command.extend(["--device", sink])
        command.append(sound_path)

        result = self._run_command(command)
        if result.returncode != 0:
            raise BluetoothSpeakerError.from_result("play test sound", result)

    def list_sinks(self) -> str:
        result = self._run_command(["pactl", "list", "short", "sinks"])
        if result.returncode != 0:
            raise BluetoothSpeakerError.from_result("list sinks", result)
        return result.stdout

    def status(self) -> BluetoothSpeakerStatus:
        result = self._run("info", self.config.device_mac)
        if result.returncode != 0:
            raise BluetoothSpeakerError.from_result("info", result)

        values = _parse_info(result.stdout)
        return BluetoothSpeakerStatus(
            paired=values.get("paired", False),
            trusted=values.get("trusted", False),
            connected=values.get("connected", False),
        )

    def _run(self, *args: str) -> subprocess.CompletedProcess[str]:
        return self._run_command(["bluetoothctl", *args])

    def _run_command(self, command: list[str]) -> subprocess.CompletedProcess[str]:
        return subprocess.run(
            command,
            check=False,
            capture_output=True,
            text=True,
            timeout=self.config.command_timeout_s,
        )


class BluetoothSpeakerError(RuntimeError):
    """Raised when bluetoothctl cannot complete a speaker operation."""

    @classmethod
    def from_result(cls, action: str, result: subprocess.CompletedProcess[str]) -> "BluetoothSpeakerError":
        details = _result_text(result).strip()
        if not details:
            details = f"bluetoothctl exited with code {result.returncode}"
        return cls(f"Bluetooth speaker {action} failed: {details}")


def _parse_info(output: str) -> dict[str, bool]:
    values: dict[str, bool] = {}
    for line in output.splitlines():
        key, separator, raw_value = line.strip().partition(":")
        if not separator:
            continue

        normalized_key = key.lower()
        if normalized_key in {"paired", "trusted", "connected"}:
            values[normalized_key] = raw_value.strip().lower() == "yes"

    return values


def _result_text(result: subprocess.CompletedProcess[str]) -> str:
    return "\n".join(part for part in (result.stdout, result.stderr) if part)


def _write_silence_wav(duration_ms: int) -> str:
    sample_rate = 44100
    channels = 2
    sample_width = 2
    frame_count = int(sample_rate * duration_ms / 1000)

    with tempfile.NamedTemporaryFile(prefix="speaker_warmup_", suffix=".wav", delete=False) as file:
        path = file.name

    with wave.open(path, "wb") as wav_file:
        wav_file.setnchannels(channels)
        wav_file.setsampwidth(sample_width)
        wav_file.setframerate(sample_rate)
        wav_file.writeframes(b"\x00" * frame_count * channels * sample_width)

    return path
