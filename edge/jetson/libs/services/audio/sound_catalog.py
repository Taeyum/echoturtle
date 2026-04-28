"""Sound catalog loader based on `jetson/configs/sounds.yaml`."""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
import random
from typing import Any

import yaml


DEFAULT_SOUNDS_YAML_PATH = Path(__file__).resolve().parents[3] / "configs" / "sounds.yaml"
DEFAULT_SOUNDS_ROOT = Path(__file__).resolve().parents[3] / "configs" / "sounds"


@dataclass(frozen=True)
class SoundAction:
    mode: str
    files: tuple[str, ...]


class SoundCatalog:
    def __init__(self, *, actions: dict[str, SoundAction], sounds_root: Path):
        self.actions = actions
        self.sounds_root = sounds_root.resolve()

    @classmethod
    def from_yaml(
        cls,
        *,
        yaml_path: str | Path | None = None,
        sounds_root: str | Path | None = None,
    ) -> "SoundCatalog":
        path = Path(yaml_path).expanduser().resolve() if yaml_path else DEFAULT_SOUNDS_YAML_PATH
        root = Path(sounds_root).expanduser().resolve() if sounds_root else DEFAULT_SOUNDS_ROOT
        data = _load_yaml(path)
        actions_data = data.get("actions", {})
        if not isinstance(actions_data, dict):
            raise ValueError(f"Invalid sounds catalog actions format: {path}")

        actions: dict[str, SoundAction] = {}
        for action_name, raw in actions_data.items():
            if not isinstance(raw, dict):
                continue
            mode = str(raw.get("mode", "random")).strip().lower() or "random"
            raw_files = raw.get("files", [])
            if not isinstance(raw_files, list):
                continue
            files = tuple(_normalize_sound_entry(str(item).strip()) for item in raw_files if str(item).strip())
            if not files:
                continue
            actions[str(action_name)] = SoundAction(mode=mode, files=files)
        return cls(actions=actions, sounds_root=root)

    def list_actions(self) -> list[str]:
        return sorted(self.actions.keys())

    def pick_file(self, action: str) -> str:
        if action not in self.actions:
            raise KeyError(f"Unknown sound action: {action}")
        sound_action = self.actions[action]
        if sound_action.mode == "random":
            return random.choice(sound_action.files)
        return sound_action.files[0]

    def pick_wav(self, action: str) -> str:
        if action not in self.actions:
            raise KeyError(f"Unknown sound action: {action}")
        sound_action = self.actions[action]
        wavs = tuple(item for item in sound_action.files if item.lower().endswith(".wav"))
        if not wavs:
            raise ValueError(f"No WAV entries for action: {action}")
        if sound_action.mode == "random":
            return random.choice(wavs)
        return wavs[0]

    def action_payload(self) -> dict[str, dict[str, Any]]:
        payload: dict[str, dict[str, Any]] = {}
        for name, action in self.actions.items():
            payload[name] = {
                "mode": action.mode,
                "files": list(action.files),
            }
        return payload


def _load_yaml(path: Path) -> dict[str, Any]:
    if not path.exists():
        raise FileNotFoundError(f"Sound catalog not found: {path}")
    with path.open(encoding="utf-8") as file:
        data = yaml.safe_load(file) or {}
    if not isinstance(data, dict):
        raise ValueError(f"Sound catalog must be a YAML mapping: {path}")
    return data


def _normalize_sound_entry(raw: str) -> str:
    path = raw.strip().replace("\\", "/")
    if path.startswith("sounds/"):
        return path[len("sounds/") :]
    return path
