"""High-level action orchestration for coordinated motion and sound."""

from __future__ import annotations

import asyncio
import logging
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Any

import yaml

from jetson.apps.server_motion import SwimMotionManager
from jetson.libs.services.audio import SpeakerService
from jetson.libs.services.control.drive_service import DriveControlService


DEFAULT_ACTIONS_YAML_PATH = Path(__file__).resolve().parents[1] / "configs" / "actions.yaml"
ACTION_SERVO_FIELDS = (
    "head_x",
    "head_y",
    "front_left_x",
    "front_left_y",
    "front_right_x",
    "front_right_y",
    "rear_left_x",
    "rear_right_x",
)


@dataclass(frozen=True)
class ActionSound:
    action: str | None = None
    warmup: bool = True


@dataclass(frozen=True)
class ActionMotionFrame:
    duration_s: float
    hold_s: float
    angles: dict[str, float]


@dataclass(frozen=True)
class ActionMotion:
    frames: tuple[ActionMotionFrame, ...]
    stop_swim: bool = True
    home_on_exit: bool = False
    update_hz: float = 60.0


@dataclass(frozen=True)
class RobotAction:
    name: str
    label: str
    sound: ActionSound
    motion: ActionMotion


class ActionCatalog:
    def __init__(self, actions: dict[str, RobotAction]):
        self.actions = actions

    @classmethod
    def from_yaml(cls, path: str | Path | None = None) -> "ActionCatalog":
        yaml_path = Path(path).expanduser().resolve() if path else DEFAULT_ACTIONS_YAML_PATH
        data = _load_yaml(yaml_path)
        raw_actions = data.get("actions", {})
        if not isinstance(raw_actions, dict):
            raise ValueError(f"Invalid actions catalog format: {yaml_path}")

        actions: dict[str, RobotAction] = {}
        for name, raw in raw_actions.items():
            if not isinstance(raw, dict):
                continue
            action_name = str(name).strip()
            if not action_name:
                continue
            actions[action_name] = RobotAction(
                name=action_name,
                label=str(raw.get("label") or action_name),
                sound=_parse_sound(raw.get("sound", {})),
                motion=_parse_motion(raw.get("motion", {})),
            )
        return cls(actions)

    def get(self, name: str) -> RobotAction:
        if name not in self.actions:
            raise KeyError(f"Unknown action: {name}")
        return self.actions[name]

    def action_payload(self) -> dict[str, dict[str, Any]]:
        return {
            name: {
                "label": action.label,
                "sound": {
                    "action": action.sound.action,
                    "warmup": action.sound.warmup,
                },
                "motion": {
                    "frames": len(action.motion.frames),
                    "stop_swim": action.motion.stop_swim,
                    "home_on_exit": action.motion.home_on_exit,
                    "update_hz": action.motion.update_hz,
                },
            }
            for name, action in sorted(self.actions.items())
        }


class RobotActionManager:
    def __init__(
        self,
        service: DriveControlService,
        speaker_service: SpeakerService,
        motion_manager: SwimMotionManager | None = None,
        *,
        catalog: ActionCatalog | None = None,
    ):
        self._service = service
        self._speaker_service = speaker_service
        self._motion_manager = motion_manager
        self._catalog = catalog or ActionCatalog.from_yaml()
        self._task: asyncio.Task[None] | None = None
        self._lock = asyncio.Lock()
        self._current_action: str | None = None
        self._started_at: float | None = None
        self._last_result: dict[str, Any] | None = None

    def status_payload(self) -> dict[str, Any]:
        running = self._task is not None and not self._task.done()
        payload = {
            "status": "running" if running else "idle",
            "running": running,
            "current_action": self._current_action if running else None,
            "last_result": self._last_result,
            "available_actions": self._catalog.action_payload(),
        }
        if running and self._started_at is not None:
            payload["started_at"] = self._started_at
            payload["elapsed_s"] = max(0.0, time.monotonic() - self._started_at)
        return payload

    def current_task(self) -> asyncio.Task[None] | None:
        return self._task

    async def start_action(
        self,
        name: str,
        *,
        web_limits: dict[str, Any] | None = None,
    ) -> dict[str, Any]:
        action = self._catalog.get(name)
        async with self._lock:
            await self.stop_current(wait=True)
            self._current_action = action.name
            self._started_at = time.monotonic()
            self._last_result = None
            self._task = asyncio.create_task(self._run_action(action, web_limits))
            await asyncio.sleep(0)
            return self.status_payload()

    async def stop_current(self, *, wait: bool = False) -> None:
        task = self._task
        if task is None or task.done():
            return
        task.cancel()
        if wait:
            try:
                await task
            except asyncio.CancelledError:
                pass

    async def _run_action(
        self,
        action: RobotAction,
        web_limits: dict[str, Any] | None,
    ) -> None:
        sound_task: asyncio.Task[dict[str, Any] | None] | None = None
        motion_task: asyncio.Task[None] | None = None
        try:
            if action.sound.action:
                sound_task = asyncio.create_task(self._run_sound(action.sound))
            if action.motion.frames:
                motion_task = asyncio.create_task(self._run_motion(action.motion, web_limits))

            results: list[Any] = []
            if sound_task is not None:
                results.append(await sound_task)
            if motion_task is not None:
                await motion_task
            self._last_result = {
                "status": "ok",
                "action": action.name,
                "sound": results[0] if results else None,
            }
        except asyncio.CancelledError:
            for task in (sound_task, motion_task):
                if task is not None and not task.done():
                    task.cancel()
            self._last_result = {"status": "cancelled", "action": action.name}
            raise
        except Exception as exc:
            logging.getLogger(__name__).exception("Action failed: %s", action.name)
            self._last_result = {
                "status": "error",
                "action": action.name,
                "error": f"{type(exc).__name__}: {exc}",
            }
        finally:
            self._current_action = None

    async def _run_sound(self, sound: ActionSound) -> dict[str, Any]:
        result = await asyncio.to_thread(
            self._speaker_service.play_action,
            sound.action,
            warmup=sound.warmup,
        )
        return result.payload

    async def _run_motion(
        self,
        motion: ActionMotion,
        web_limits: dict[str, Any] | None,
    ) -> None:
        if self._motion_manager is not None and motion.stop_swim:
            self._motion_manager.stop_swim()
            await self._motion_manager.wait_stopped(timeout=0.35)

        current = self._current_field_angles()
        for frame in motion.frames:
            target = dict(current)
            target.update(
                {
                    field: self._clamp_servo_angle(angle, field, web_limits)
                    for field, angle in frame.angles.items()
                    if field in ACTION_SERVO_FIELDS
                }
            )
            await self._transition_to(target, frame.duration_s, motion.update_hz)
            current = target
            if frame.hold_s > 0.0:
                await asyncio.sleep(frame.hold_s)

        if motion.home_on_exit:
            await self._transition_to(
                self._home_field_angles(web_limits),
                0.25,
                motion.update_hz,
            )

    async def _transition_to(
        self,
        target: dict[str, float],
        duration_s: float,
        update_hz: float,
    ) -> None:
        start = self._current_field_angles()
        fields = tuple(field for field in ACTION_SERVO_FIELDS if field in target)
        steps = max(1, int(max(0.0, duration_s) * max(1.0, update_hz)))
        interval_s = 1.0 / max(1.0, update_hz)
        for index in range(1, steps + 1):
            t = index / steps
            eased = t * t * (3.0 - 2.0 * t)
            self._apply_field_angles(
                {
                    field: start[field] + (target[field] - start[field]) * eased
                    for field in fields
                }
            )
            await asyncio.sleep(interval_s)

    def _apply_field_angles(self, field_angles: dict[str, float]) -> None:
        servo_name_angles = {
            self._service.servo_name_by_field[field_name]: angle
            for field_name, angle in field_angles.items()
            if field_name in self._service.servo_name_by_field
        }
        self._service.controller.set_servo_angles(servo_name_angles)
        self._service._last_servo_angles_by_field.update(field_angles)

    def _current_field_angles(self) -> dict[str, float]:
        return {
            field_name: float(
                self._service._last_servo_angles_by_field.get(
                    field_name,
                    self._service._home_angle_for_field(field_name),
                )
            )
            for field_name in ACTION_SERVO_FIELDS
        }

    def _home_field_angles(self, web_limits: dict[str, Any] | None) -> dict[str, float]:
        return {
            field_name: self._limit_for_field(field_name, web_limits)["home"]
            for field_name in ACTION_SERVO_FIELDS
        }

    def _clamp_servo_angle(
        self,
        angle: float,
        field_name: str,
        web_limits: dict[str, Any] | None,
    ) -> float:
        limit = self._limit_for_field(field_name, web_limits)
        return max(limit["min"], min(limit["max"], float(angle)))

    def _limit_for_field(
        self,
        field_name: str,
        web_limits: dict[str, Any] | None,
    ) -> dict[str, float]:
        if isinstance(web_limits, dict):
            servos = web_limits.get("servos")
            servo = servos.get(field_name) if isinstance(servos, dict) else None
            if isinstance(servo, dict):
                try:
                    min_angle = float(servo.get("min", self._service._home_angle_for_field(field_name)))
                    max_angle = float(servo.get("max", self._service._home_angle_for_field(field_name)))
                    home_angle = float(servo.get("home", self._service._home_angle_for_field(field_name)))
                    if min_angle > max_angle:
                        min_angle, max_angle = max_angle, min_angle
                    home_angle = max(min_angle, min(max_angle, home_angle))
                    return {"min": min_angle, "max": max_angle, "home": home_angle}
                except (TypeError, ValueError):
                    pass

        servo_name = self._service.servo_name_by_field.get(field_name)
        servo_config = None
        if servo_name is not None:
            servo_config = getattr(self._service.controller.config.servos, "servos", {}).get(servo_name)
        if servo_config is None:
            return {"min": 0.0, "max": 180.0, "home": 90.0}
        return {
            "min": float(servo_config.min_angle),
            "max": float(servo_config.max_angle),
            "home": float(servo_config.home_angle),
        }


def _load_yaml(path: Path) -> dict[str, Any]:
    if not path.exists():
        return {"actions": {}}
    with path.open(encoding="utf-8") as file:
        data = yaml.safe_load(file) or {}
    if not isinstance(data, dict):
        raise ValueError(f"Actions catalog must be a YAML mapping: {path}")
    return data


def _parse_sound(raw: Any) -> ActionSound:
    if not isinstance(raw, dict):
        raw = {}
    action = raw.get("action")
    return ActionSound(
        action=str(action).strip() if action else None,
        warmup=_bool_like(raw.get("warmup"), True),
    )


def _parse_motion(raw: Any) -> ActionMotion:
    if not isinstance(raw, dict):
        raw = {}
    raw_frames = raw.get("frames", [])
    if not isinstance(raw_frames, list):
        raw_frames = []
    frames = tuple(_parse_frame(item) for item in raw_frames if isinstance(item, dict))
    return ActionMotion(
        frames=frames,
        stop_swim=_bool_like(raw.get("stop_swim"), True),
        home_on_exit=_bool_like(raw.get("home_on_exit"), False),
        update_hz=max(1.0, float(raw.get("update_hz", 60.0))),
    )


def _parse_frame(raw: dict) -> ActionMotionFrame:
    angles = raw.get("angles", {})
    if not isinstance(angles, dict):
        angles = {}
    return ActionMotionFrame(
        duration_s=max(0.0, float(raw.get("duration_s", 0.2))),
        hold_s=max(0.0, float(raw.get("hold_s", 0.0))),
        angles={
            str(field): float(angle)
            for field, angle in angles.items()
            if str(field) in ACTION_SERVO_FIELDS
        },
    )


def _bool_like(value: Any, default: bool) -> bool:
    if value is None:
        return default
    if isinstance(value, bool):
        return value
    return str(value).strip().lower() in ("1", "true", "yes", "on")
