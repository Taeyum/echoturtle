"""Robot profile config loader."""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
from typing import Any

import yaml


DEFAULT_ROBOT_SELECTOR_PATH = Path(__file__).resolve().parents[2] / "configs" / "robot.yaml"


@dataclass(frozen=True)
class RobotConfig:
    """Loaded robot profile config."""

    profile: str
    path: Path
    data: dict[str, Any]

    @property
    def robot_id(self) -> str:
        return str(self.data.get("robot_id", self.profile))

    @property
    def physical(self) -> dict[str, Any]:
        return _section(self.data, "physical")

    @property
    def drive(self) -> dict[str, Any]:
        return _section(self.data, "drive")

    @property
    def capabilities(self) -> dict[str, Any]:
        return _section(self.data, "capabilities")

    @property
    def relay(self) -> dict[str, Any]:
        return _section(self.data, "relay")

    @property
    def speaker(self) -> dict[str, Any]:
        return _section(self.data, "speaker")

    @property
    def audio(self) -> dict[str, Any]:
        return _section(self.data, "audio")

    @property
    def runtime(self) -> dict[str, Any]:
        return _section(self.data, "runtime")

    @property
    def telemetry(self) -> dict[str, Any]:
        return _section(self.data, "telemetry")

    @property
    def control(self) -> dict[str, Any]:
        return _section(self.data, "control")

    def has_capability(self, name: str) -> bool:
        return bool(self.capabilities.get(name, False))


def load_robot_config(config_path: str | Path | None = None) -> RobotConfig:
    """Load a direct robot profile YAML or a selector YAML with selected_profile."""

    selector_path = Path(config_path).expanduser() if config_path else DEFAULT_ROBOT_SELECTOR_PATH
    selector_path = selector_path.resolve()
    data = _load_yaml(selector_path)

    if "selected_profile" not in data:
        profile = str(data.get("robot_id", selector_path.stem))
        return RobotConfig(profile=profile, path=selector_path, data=data)

    profile = str(data["selected_profile"])
    profile_path = selector_path.parent / "robots" / f"{profile}.yaml"
    profile_data = _load_yaml(profile_path)
    return RobotConfig(profile=profile, path=profile_path, data=profile_data)


def _load_yaml(path: Path) -> dict[str, Any]:
    if not path.exists():
        raise FileNotFoundError(f"Robot config not found: {path}")

    with path.open(encoding="utf-8") as file:
        data = yaml.safe_load(file) or {}

    if not isinstance(data, dict):
        raise ValueError(f"Robot config must be a YAML mapping: {path}")
    return data


def _section(data: dict[str, Any], name: str) -> dict[str, Any]:
    value = data.get(name, {})
    if not isinstance(value, dict):
        raise ValueError(f"Robot config section must be a YAML mapping: {name}")
    return value
