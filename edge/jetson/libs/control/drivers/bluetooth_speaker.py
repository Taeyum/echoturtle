"""Bluetooth speaker connection driver using bluetoothctl."""

from __future__ import annotations

import subprocess
import os
import tempfile
import threading
import time
import wave
from dataclasses import dataclass
from pathlib import Path


@dataclass(frozen=True)
class BluetoothSpeakerConfig:
    """Bluetooth speaker identity and command timeout."""

    device_mac: str
    device_name: str = ""
    command_timeout_s: float = 15.0
    warmup_silence_ms: int = 700
    volume_percent: int | None = None
    playback_poll_interval_s: float = 0.03
    stop_wait_timeout_s: float = 0.5
    communicate_timeout_s: float = 0.2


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
        self._play_lock = threading.Lock()
        self._active_play_process: subprocess.Popen[str] | None = None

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

    def play_silence(self, duration_ms: int | None = None, *, should_continue=None) -> None:
        duration = self.config.warmup_silence_ms if duration_ms is None else duration_ms
        if duration <= 0:
            return

        silence_path = _write_silence_wav(duration)
        try:
            self._play_file(silence_path, should_continue=should_continue)
        finally:
            try:
                os.remove(silence_path)
            except FileNotFoundError:
                pass

    def play_test_sound(
        self,
        sound_path: str,
        *,
        warmup: bool = True,
        should_continue=None,
    ) -> None:
        self.play_wav(sound_path, warmup=warmup, should_continue=should_continue)

    def play_wav(self, sound_path: str, *, warmup: bool = True, should_continue=None) -> None:
        _validate_wav_file(sound_path)
        if warmup:
            self.play_silence(should_continue=should_continue)
        self._play_file(sound_path, should_continue=should_continue)

    def stop_playback(self) -> None:
        with self._play_lock:
            process = self._active_play_process
            if process is None or process.poll() is not None:
                self._active_play_process = None
                return
            process.terminate()
            try:
                process.wait(timeout=self.config.stop_wait_timeout_s)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait(timeout=self.config.stop_wait_timeout_s)
            finally:
                self._active_play_process = None

    def _play_file(self, sound_path: str, *, should_continue=None) -> None:
        sink = self.find_sink()
        command = ["paplay"]
        if sink:
            command.extend(["--device", sink])
        command.append(sound_path)

        if should_continue is not None and not should_continue():
            raise BluetoothSpeakerInterrupted("Playback interrupted by a newer request.")

        process = subprocess.Popen(
            command,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
        )
        interrupted = False
        stdout = ""
        stderr = ""

        with self._play_lock:
            self._active_play_process = process

        try:
            while True:
                if should_continue is not None and not should_continue():
                    interrupted = True
                    self.stop_playback()
                    break

                if process.poll() is not None:
                    break
                time.sleep(self.config.playback_poll_interval_s)

            stdout, stderr = process.communicate(timeout=self.config.communicate_timeout_s)
        except subprocess.TimeoutExpired:
            interrupted = True
            self.stop_playback()
            stdout, stderr = process.communicate(timeout=self.config.communicate_timeout_s)
        finally:
            with self._play_lock:
                if self._active_play_process is process:
                    self._active_play_process = None

        result = subprocess.CompletedProcess(
            args=command,
            returncode=process.returncode if process.returncode is not None else 1,
            stdout=stdout,
            stderr=stderr,
        )
        if interrupted:
            raise BluetoothSpeakerInterrupted("Playback interrupted by a newer request.")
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


class BluetoothSpeakerInterrupted(BluetoothSpeakerError):
    """Raised when a newer playback request interrupts the current one."""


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


def _validate_wav_file(sound_path: str) -> None:
    path = Path(sound_path).expanduser()
    if path.suffix.lower() != ".wav":
        raise BluetoothSpeakerError(f"WAV only playback is supported: {path}")
    if not path.is_file():
        raise BluetoothSpeakerError(f"WAV file not found: {path}")
    try:
        with wave.open(str(path), "rb"):
            pass
    except wave.Error as exc:
        raise BluetoothSpeakerError(f"Invalid WAV file: {path} ({exc})") from exc
