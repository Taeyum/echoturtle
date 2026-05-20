"""System-test scenario draft for RobotRuntime."""

from __future__ import annotations

from pathlib import Path

import pytest

from jetson.libs.services.audio.sound_catalog import SoundCatalog


@pytest.mark.skip(reason="Scenario draft only; requires hardware and runtime process wiring.")
def test_robot_runtime_system_scenario_draft():
    """Draft scenario:

    1. Boot runtime with selected robot profile.
    2. Verify services are instantiated (drive/telemetry/speaker/relay).
    3. Connect speaker and read telemetry snapshot including speaker state.
    4. Run drive command for a short interval and verify watchdog stop.
    5. Trigger sound action playback and verify latest-wins interruption policy.
    6. Toggle relay ON/OFF when relay capability is enabled.
    7. Trigger stop_all() and then cleanup(); no dangling hardware process remains.
    """

    assert True


def test_sound_catalog_loads_actions():
    catalog = SoundCatalog.from_yaml()
    assert isinstance(catalog.list_actions(), list)
    assert all(isinstance(name, str) for name in catalog.list_actions())


def test_sound_catalog_normalizes_sounds_prefix(tmp_path: Path):
    yaml_path = tmp_path / "sounds.yaml"
    sounds_root = tmp_path / "sounds"
    sounds_root.mkdir()
    (sounds_root / "a.wav").write_bytes(b"RIFF0000WAVE")
    yaml_path.write_text(
        "actions:\n"
        "  hello:\n"
        "    mode: random\n"
        "    files:\n"
        "      - sounds/a.wav\n",
        encoding="utf-8",
    )
    catalog = SoundCatalog.from_yaml(yaml_path=yaml_path, sounds_root=sounds_root)
    assert catalog.pick_wav("hello") == "a.wav"


def test_sound_catalog_discovers_folder_actions(tmp_path: Path):
    yaml_path = tmp_path / "sounds.yaml"
    sounds_root = tmp_path / "sounds"
    action_dir = sounds_root / "discovery"
    action_dir.mkdir(parents=True)
    (action_dir / "found_a.wav").write_bytes(b"RIFF0000WAVE")
    (action_dir / "found_b.wav").write_bytes(b"RIFF0000WAVE")
    yaml_path.write_text("actions: {}\n", encoding="utf-8")

    catalog = SoundCatalog.from_yaml(yaml_path=yaml_path, sounds_root=sounds_root)

    assert "discovery" in catalog.list_actions()
    assert catalog.pick_wav("discovery") in {
        "discovery/found_a.wav",
        "discovery/found_b.wav",
    }


def test_sound_catalog_yaml_overrides_folder_action(tmp_path: Path):
    yaml_path = tmp_path / "sounds.yaml"
    sounds_root = tmp_path / "sounds"
    action_dir = sounds_root / "discovery"
    action_dir.mkdir(parents=True)
    (action_dir / "auto.wav").write_bytes(b"RIFF0000WAVE")
    (sounds_root / "manual.wav").write_bytes(b"RIFF0000WAVE")
    yaml_path.write_text(
        "actions:\n"
        "  discovery:\n"
        "    mode: first\n"
        "    files:\n"
        "      - manual.wav\n",
        encoding="utf-8",
    )

    catalog = SoundCatalog.from_yaml(yaml_path=yaml_path, sounds_root=sounds_root)

    assert catalog.pick_wav("discovery") == "manual.wav"
