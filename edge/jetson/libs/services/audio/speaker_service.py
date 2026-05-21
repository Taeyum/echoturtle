"""Bluetooth speaker service for runtime apps."""

from __future__ import annotations

import os
import subprocess
import threading
import time
from dataclasses import dataclass
from pathlib import Path

from jetson.libs.config import RobotConfig
from jetson.libs.services.audio.sound_catalog import SoundCatalog
from jetson.libs.control import (
    BluetoothSpeakerConfig,
    BluetoothSpeakerDriver,
    BluetoothSpeakerError,
    BluetoothSpeakerInterrupted,
)


DEFAULT_SOUNDS_ROOT = Path(__file__).resolve().parents[3] / "configs" / "sounds"
DEFAULT_SOUNDS_YAML = Path(__file__).resolve().parents[3] / "configs" / "sounds.yaml"


@dataclass(frozen=True)
class SpeakerCommandResult:
    ok: bool
    payload: dict


@dataclass(frozen=True)
class SpeakerServiceConfig:
    status_cache_ttl_s: float = 1.5
    ensure_pulseaudio: bool = True
    ensure_default_sink_on_connect: bool = True
    auto_unmute_on_connect: bool = True
    auto_set_volume_on_connect: bool = True


class SpeakerService:
    def __init__(
        self,
        *,
        enabled: bool,
        driver: BluetoothSpeakerDriver | None,
        device_name: str = "",
        device_mac: str = "",
        sounds_root: Path | None = None,
        sounds_yaml: Path | None = None,
        config: SpeakerServiceConfig | None = None,
        sound_catalog: SoundCatalog | None = None,
    ):
        self.enabled = enabled
        self.driver = driver
        self.device_name = device_name
        self.device_mac = device_mac
        self.sounds_root = (sounds_root or DEFAULT_SOUNDS_ROOT).resolve()
        self.sounds_yaml = (sounds_yaml or DEFAULT_SOUNDS_YAML).resolve()
        self.config = config or SpeakerServiceConfig()
        self.sound_catalog = sound_catalog or _safe_load_sound_catalog(
            sounds_yaml=self.sounds_yaml,
            sounds_root=self.sounds_root,
        )
        self._lock = threading.Lock()
        self._last_status: dict | None = None
        self._last_status_at = 0.0
        self._playback_seq = 0

    @classmethod
    def from_robot_config(cls, robot_config: RobotConfig) -> "SpeakerService":
        speaker = robot_config.speaker
        audio = robot_config.audio
        enabled = robot_config.has_capability("speaker") and bool(speaker.get("enabled", True))
        sounds_root = _resolve_jetson_path(audio.get("sounds_root"), DEFAULT_SOUNDS_ROOT)
        sounds_yaml = _resolve_jetson_path(audio.get("sounds_yaml"), DEFAULT_SOUNDS_YAML)
        service_config = SpeakerServiceConfig(
            status_cache_ttl_s=float(audio.get("status_cache_ttl_s", 1.5)),
            ensure_pulseaudio=bool(audio.get("ensure_pulseaudio", True)),
            ensure_default_sink_on_connect=bool(audio.get("ensure_default_sink_on_connect", True)),
            auto_unmute_on_connect=bool(audio.get("auto_unmute_on_connect", True)),
            auto_set_volume_on_connect=bool(audio.get("auto_set_volume_on_connect", True)),
        )
        if not enabled:
            return cls(
                enabled=False,
                driver=None,
                sounds_root=sounds_root,
                sounds_yaml=sounds_yaml,
                config=service_config,
            )

        config = BluetoothSpeakerConfig(
            device_mac=str(speaker.get("device_mac") or ""),
            device_name=str(speaker.get("device_name") or ""),
            command_timeout_s=float(speaker.get("command_timeout_s", 15.0)),
            warmup_silence_ms=int(speaker.get("warmup_silence_ms", 700)),
            volume_percent=int(speaker.get("volume_percent", 80)),
            playback_poll_interval_s=float(audio.get("playback_poll_interval_s", 0.03)),
            stop_wait_timeout_s=float(audio.get("stop_wait_timeout_s", 0.5)),
            communicate_timeout_s=float(audio.get("communicate_timeout_s", 0.2)),
        )
        return cls(
            enabled=True,
            driver=BluetoothSpeakerDriver(config),
            device_name=config.device_name,
            device_mac=config.device_mac,
            sounds_root=sounds_root,
            sounds_yaml=sounds_yaml,
            config=service_config,
            sound_catalog=_safe_load_sound_catalog(
                sounds_yaml=sounds_yaml,
                sounds_root=sounds_root,
            ),
        )

    def cleanup(self) -> None:
        if self.driver is not None:
            self.driver.stop_playback()

    def status_payload(self, *, force: bool = False, cache_ttl_s: float | None = None) -> dict:
        if not self.enabled or self.driver is None:
            return self._disabled_payload()

        ttl = self.config.status_cache_ttl_s if cache_ttl_s is None else cache_ttl_s
        now = time.monotonic()
        if not force and self._last_status and now - self._last_status_at < ttl:
            return dict(self._last_status)

        with self._lock:
            if not force and self._last_status and now - self._last_status_at < ttl:
                return dict(self._last_status)
            payload = self._read_status_payload()
            self._last_status = dict(payload)
            self._last_status_at = time.monotonic()
            return payload

    def connect(self, *, pair: bool = False, ensure_default_sink: bool | None = None) -> SpeakerCommandResult:
        if not self.enabled or self.driver is None:
            payload = self._disabled_payload()
            return SpeakerCommandResult(ok=False, payload=payload)

        use_default_sink = self.config.ensure_default_sink_on_connect if ensure_default_sink is None else ensure_default_sink
        try:
            with self._lock:
                self._ensure_pulseaudio()
                self.driver.ensure_connected(pair=pair)
                if use_default_sink:
                    self.driver.set_default_sink()
                if self.config.auto_unmute_on_connect:
                    self.driver.unmute()
                if self.config.auto_set_volume_on_connect:
                    self.driver.set_volume()
            payload = self.status_payload(force=True)
            return SpeakerCommandResult(ok=payload.get("status") == "ok", payload=payload)
        except Exception as exc:
            return SpeakerCommandResult(ok=False, payload=self._error_payload(exc))

    def play_wav(self, sound_path: str, *, warmup: bool = True) -> SpeakerCommandResult:
        if not self.enabled or self.driver is None:
            payload = self._disabled_payload()
            return SpeakerCommandResult(ok=False, payload=payload)

        try:
            resolved_path, relative_path = self._resolve_sound_path(sound_path)
            playback_seq = self._begin_latest_playback()
            self.driver.play_wav(
                str(resolved_path),
                warmup=warmup,
                should_continue=lambda: self._is_latest_playback(playback_seq),
            )
            payload = self.status_payload(force=True)
            payload["last_played_wav"] = relative_path
            return SpeakerCommandResult(ok=True, payload=payload)
        except BluetoothSpeakerInterrupted:
            return SpeakerCommandResult(ok=False, payload=self._superseded_payload())
        except Exception as exc:
            return SpeakerCommandResult(ok=False, payload=self._error_payload(exc))

    def play_action(self, action_name: str, *, warmup: bool = True) -> SpeakerCommandResult:
        try:
            relative_wav = self.sound_catalog.pick_wav(action_name)
        except Exception as exc:
            return SpeakerCommandResult(
                ok=False,
                payload={
                    "status": "error",
                    "error": f"{type(exc).__name__}: {exc}",
                    "action": action_name,
                    "sounds_root": str(self.sounds_root),
                    "available_actions": self.sound_catalog.action_payload(),
                },
            )
        result = self.play_wav(relative_wav, warmup=warmup)
        result.payload["last_played_action"] = action_name
        return result

    def stop_playback(self) -> None:
        if self.driver is None:
            return
        with self._lock:
            self._playback_seq += 1
        self.driver.stop_playback()

    def _read_status_payload(self) -> dict:
        try:
            status = self.driver.status()
            return {
                "status": "ok",
                "error": None,
                "device_name": self.device_name,
                "device_mac": self.device_mac,
                "sounds_root": str(self.sounds_root),
                "sounds_yaml": str(self.sounds_yaml),
                "available_wavs": self.list_available_wavs(),
                "available_actions": self.sound_catalog.action_payload(),
                "paired": status.paired,
                "trusted": status.trusted,
                "connected": status.connected,
            }
        except Exception as exc:
            return self._error_payload(exc)

    def _disabled_payload(self) -> dict:
        return {
            "status": "disabled",
            "error": None,
            "device_name": self.device_name,
            "device_mac": self.device_mac,
            "sounds_root": str(self.sounds_root),
            "sounds_yaml": str(self.sounds_yaml),
            "available_wavs": self.list_available_wavs(),
            "available_actions": self.sound_catalog.action_payload(),
            "paired": False,
            "trusted": False,
            "connected": False,
        }

    def _error_payload(self, exc: Exception) -> dict:
        return {
            "status": "error",
            "error": f"{type(exc).__name__}: {exc}",
            "device_name": self.device_name,
            "device_mac": self.device_mac,
            "sounds_root": str(self.sounds_root),
            "sounds_yaml": str(self.sounds_yaml),
            "available_wavs": self.list_available_wavs(),
            "available_actions": self.sound_catalog.action_payload(),
            "paired": False,
            "trusted": False,
            "connected": False,
        }

    def _ensure_pulseaudio(self) -> None:
        if not self.config.ensure_pulseaudio:
            return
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
            raise BluetoothSpeakerError(
                "PulseAudio is not available. Run `pactl info` and check the user service status."
            )

    def _begin_latest_playback(self) -> int:
        with self._lock:
            self._playback_seq += 1
            seq = self._playback_seq
        self.driver.stop_playback()
        return seq

    def _is_latest_playback(self, seq: int) -> bool:
        with self._lock:
            return seq == self._playback_seq

    def list_available_wavs(self) -> list[str]:
        if not self.sounds_root.exists():
            return []
        files: list[str] = []
        for path in self.sounds_root.rglob("*"):
            if not path.is_file():
                continue
            if path.suffix.lower() != ".wav":
                continue
            files.append(path.relative_to(self.sounds_root).as_posix())
        files.sort()
        return files

    def _resolve_sound_path(self, sound_path: str) -> tuple[Path, str]:
        raw = (sound_path or "").strip()
        if not raw:
            raise BluetoothSpeakerError("sound_path is required")

        candidate = Path(raw).expanduser()
        if candidate.is_absolute():
            resolved = candidate.resolve()
        else:
            resolved = (self.sounds_root / candidate).resolve()

        if not resolved.is_file():
            raise BluetoothSpeakerError(f"WAV file not found: {resolved}")
        if resolved.suffix.lower() != ".wav":
            raise BluetoothSpeakerError(f"WAV only playback is supported: {resolved}")
        if not resolved.is_relative_to(self.sounds_root):
            raise BluetoothSpeakerError(f"Only files under sounds root are allowed: {self.sounds_root}")

        relative = resolved.relative_to(self.sounds_root).as_posix()
        return resolved, relative

    def _superseded_payload(self) -> dict:
        return {
            "status": "superseded",
            "error": "Playback interrupted by a newer request.",
            "device_name": self.device_name,
            "device_mac": self.device_mac,
            "sounds_root": str(self.sounds_root),
            "sounds_yaml": str(self.sounds_yaml),
            "available_wavs": self.list_available_wavs(),
            "available_actions": self.sound_catalog.action_payload(),
            "paired": False,
            "trusted": False,
            "connected": False,
        }


def _run(command: list[str]) -> subprocess.CompletedProcess[str]:
    return subprocess.run(command, check=False, capture_output=True, text=True)


def _safe_load_sound_catalog(
    *,
    sounds_yaml: Path | None = None,
    sounds_root: Path | None = None,
) -> SoundCatalog:
    try:
        return SoundCatalog.from_yaml(yaml_path=sounds_yaml, sounds_root=sounds_root)
    except Exception:
        root = sounds_root.resolve() if sounds_root else DEFAULT_SOUNDS_ROOT.resolve()
        return SoundCatalog(actions={}, sounds_root=root)


def _resolve_jetson_path(raw_path: object, fallback: Path) -> Path:
    if not raw_path:
        return fallback.resolve()
    candidate = Path(str(raw_path)).expanduser()
    if candidate.is_absolute():
        return candidate.resolve()
    jetson_root = Path(__file__).resolve().parents[3]
    return (jetson_root / candidate).resolve()
