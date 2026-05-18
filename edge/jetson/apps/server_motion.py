from __future__ import annotations

import asyncio
import logging
import math
import time
from typing import Any

from jetson.libs.services.control.drive_service import DriveControlService

FRONT_SERVO_FIELDS = (
    "front_left_x",
    "front_left_y",
    "front_right_x",
    "front_right_y",
)
REAR_SERVO_FIELDS = (
    "rear_left_x",
    "rear_right_x",
)
KEYFRAMES = (
    (0.00, (-1.0, -0.3, +1.0, +0.3)),
    (0.20, (-0.4, +1.0, +0.4, -1.0)),
    (0.65, (+1.0, +0.8, -1.0, -0.8)),
    (0.82, (+0.2, -0.2, -0.2, +0.2)),
    (1.00, (-1.0, -0.3, +1.0, +0.3)),
)
PREPARE_FACTORS = (-1.0, -1.0, +1.0, +1.0)
DEFAULTS = {
    "cycle_sec": 3.0,
    "center_mode": "range-mid",
    "prepare_sec": 3.0,
    "update_hz": 60.0,
    "rear": True,
    "home_on_exit": True,
    "cycles": 0.0,
}
INVERSIONS = {
    "front_left_x": -1.0,
    "front_left_y": -1.0,
    "front_right_x": -1.0,
    "front_right_y": -1.0,
    "rear_left_x": 1.0,
    "rear_right_x": -1.0,
}
REAR_PHASE_OFFSET = 0.5
SWIM_DRIVE_DEADBAND = 0.03
SWIM_ACTIVE_EPSILON = 0.01
SWIM_SPEED_SMOOTHING_SEC = 0.18
SWIM_ANGLE_SMOOTHING_SEC = 0.08
LINKED_SPEED_SCALE = 2.8


class SwimMotionManager:
    def __init__(self, service: DriveControlService):
        self._service = service
        self._task: asyncio.Task[None] | None = None
        self._stop_event = asyncio.Event()
        self._task_lock = asyncio.Lock()
        self._started_at: float | None = None
        self._params: dict[str, Any] = {}
        self._drive_left = 0.0
        self._drive_right = 0.0
        self._linked_speed = 0.0
        self._linked_direction = 1.0
        self._left_phase = 0.0
        self._right_phase = 0.0
        self._last_field_angles: dict[str, float] = {}

    def is_running(self) -> bool:
        return self._task is not None and not self._task.done()

    def is_drive_linked(self) -> bool:
        return self.is_running() and bool(self._params.get("drive_linked", False))

    def set_drive(self, left: float, right: float) -> None:
        self._drive_left = max(-1.0, min(1.0, float(left)))
        self._drive_right = max(-1.0, min(1.0, float(right)))

    def status_payload(self) -> dict[str, Any]:
        payload = {
            "status": "running" if self.is_running() else "idle",
            "running": self.is_running(),
            "params": self._params,
            "drive": {
                "left": round(self._drive_left, 3),
                "right": round(self._drive_right, 3),
                "linked_speed": round(self._linked_speed, 3),
                "linked_direction": round(self._linked_direction, 3),
            },
            "phase": {
                "left": round(self._left_phase % 1.0, 3),
                "right": round(self._right_phase % 1.0, 3),
            },
        }
        if self._started_at is not None:
            payload["started_at"] = self._started_at
            payload["elapsed_s"] = max(0.0, time.monotonic() - self._started_at)
        return payload

    async def start_swim(
        self,
        *,
        cycle_sec: float = DEFAULTS["cycle_sec"],
        center_mode: str = DEFAULTS["center_mode"],
        prepare_sec: float = DEFAULTS["prepare_sec"],
        update_hz: float = DEFAULTS["update_hz"],
        rear: bool = DEFAULTS["rear"],
        home_on_exit: bool = DEFAULTS["home_on_exit"],
        cycles: float = DEFAULTS["cycles"],
        drive_linked: bool = False,
        linked_speed_scale: float = LINKED_SPEED_SCALE,
        web_limits: dict[str, Any] | None = None,
    ) -> None:
        if cycle_sec <= 0.0:
            raise ValueError("cycle_sec must be greater than 0")
        if prepare_sec < 0.0:
            raise ValueError("prepare_sec must be 0 or greater")
        if update_hz <= 0.0:
            raise ValueError("update_hz must be greater than 0")
        if cycles < 0.0:
            raise ValueError("cycles must be 0 or greater")
        if linked_speed_scale <= 0.0:
            raise ValueError("linked_speed_scale must be greater than 0")
        center_mode = self._normalized_center_mode(center_mode)

        async with self._task_lock:
            if self.is_running():
                raise RuntimeError("Swim motion is already running")
            self._stop_event = asyncio.Event()
            self._started_at = time.monotonic()
            self._params = {
                "cycle_sec": cycle_sec,
                "center_mode": center_mode,
                "prepare_sec": prepare_sec,
                "update_hz": update_hz,
                "rear": rear,
                "home_on_exit": home_on_exit,
                "cycles": cycles,
                "drive_linked": drive_linked,
                "linked_speed_scale": linked_speed_scale,
                "web_limits": web_limits,
            }
            self._left_phase = 0.0
            self._right_phase = 0.0
            self._linked_speed = 0.0
            self._linked_direction = 1.0
            self._last_field_angles = self._current_field_angles()
            self._task = asyncio.create_task(self._run_swim_task())
            await asyncio.sleep(0)

    def stop_swim(self) -> bool:
        if not self.is_running():
            return False
        self._stop_event.set()
        return True

    async def wait_stopped(self, timeout: float = 1.0) -> None:
        task = self._task
        if task is None or task.done():
            return
        try:
            await asyncio.wait_for(asyncio.shield(task), timeout=timeout)
        except asyncio.TimeoutError:
            return

    async def _run_swim_task(self) -> None:
        try:
            await self._run_swim(**self._params)
        except asyncio.CancelledError:
            pass
        except Exception:
            logging.getLogger(__name__).exception("Swim motion failed")
        finally:
            if self._params.get("home_on_exit", True):
                self._service.stop_all()

    async def _run_swim(
        self,
        cycle_sec: float,
        center_mode: str,
        prepare_sec: float,
        update_hz: float,
        rear: bool,
        home_on_exit: bool,
        cycles: float,
        drive_linked: bool,
        linked_speed_scale: float,
        web_limits: dict[str, Any] | None = None,
    ) -> None:
        centers = self._centers_from_limits(web_limits, center_mode)
        x_amp = self._default_shared_amplitude(("front_left_x", "front_right_x"), centers, web_limits)
        y_amp = self._default_shared_amplitude(("front_left_y", "front_right_y"), centers, web_limits)
        rear_x_amp = self._default_shared_amplitude(REAR_SERVO_FIELDS, centers, web_limits)

        if prepare_sec > 0.0:
            self._apply_field_angles(
                self._prepare_angles(centers, x_amp, y_amp, rear_x_amp, rear, web_limits)
            )
            await self._wait_or_stop(prepare_sec)
            if self._stop_event.is_set():
                return

        interval_s = 1.0 / update_hz
        start_time = time.monotonic()
        next_tick = start_time
        last_tick = start_time

        while not self._stop_event.is_set() and not self._reached_cycle_limit(start_time, cycle_sec, cycles):
            now = time.monotonic()
            dt = max(0.0, now - last_tick)
            last_tick = now
            left_active, right_active = self._advance_phases(
                dt,
                cycle_sec,
                drive_linked,
                linked_speed_scale,
            )
            self._apply_field_angles(
                self._swim_angles_for_phases(
                    centers,
                    x_amp,
                    y_amp,
                    rear_x_amp,
                    rear,
                    self._left_phase,
                    self._right_phase,
                    left_active,
                    right_active,
                    web_limits,
                ),
                dt=dt,
            )
            next_tick += interval_s
            sleep_s = next_tick - time.monotonic()
            if sleep_s > 0.0:
                await self._wait_or_stop(sleep_s)
            else:
                next_tick = time.monotonic()
                last_tick = next_tick

    async def _wait_or_stop(self, timeout: float) -> None:
        try:
            await asyncio.wait_for(self._stop_event.wait(), timeout=timeout)
        except asyncio.TimeoutError:
            return

    def _prepare_angles(
        self,
        centers: dict[str, float],
        x_amp: float,
        y_amp: float,
        rear_x_amp: float,
        rear: bool,
        web_limits: dict[str, Any] | None,
    ) -> dict[str, float]:
        angles = self._front_flipper_angles(centers, PREPARE_FACTORS, x_amp, y_amp, web_limits)
        if rear:
            angles.update(
                {
                    "rear_left_x": self._clamp_servo_angle(
                        centers["rear_left_x"], "rear_left_x", web_limits
                    ),
                    "rear_right_x": self._clamp_servo_angle(
                        centers["rear_right_x"], "rear_right_x", web_limits
                    ),
                }
            )
        return angles

    def _swim_angles(
        self,
        centers: dict[str, float],
        x_amp: float,
        y_amp: float,
        rear_x_amp: float,
        rear: bool,
        phase: float,
        web_limits: dict[str, Any] | None,
    ) -> dict[str, float]:
        return self._swim_angles_for_phases(
            centers,
            x_amp,
            y_amp,
            rear_x_amp,
            rear,
            phase,
            phase,
            True,
            True,
            web_limits,
        )

    def _swim_angles_for_phases(
        self,
        centers: dict[str, float],
        x_amp: float,
        y_amp: float,
        rear_x_amp: float,
        rear: bool,
        left_phase: float,
        right_phase: float,
        left_active: bool,
        right_active: bool,
        web_limits: dict[str, Any] | None,
    ) -> dict[str, float]:
        if not left_active and not right_active:
            return self._center_angles(centers, rear, web_limits)

        left_factors = self._factors_at_phase(left_phase) if left_active else (0.0, 0.0, 0.0, 0.0)
        right_factors = self._factors_at_phase(right_phase) if right_active else (0.0, 0.0, 0.0, 0.0)
        factors = (
            left_factors[0],
            left_factors[1],
            right_factors[2],
            right_factors[3],
        )
        angles = self._front_flipper_angles(
            centers,
            factors,
            x_amp,
            y_amp,
            web_limits,
        )
        if rear:
            left_rear_factor = (
                math.sin(2.0 * math.pi * ((left_phase + REAR_PHASE_OFFSET) % 1.0))
                if left_active
                else 0.0
            )
            right_rear_factor = (
                math.sin(2.0 * math.pi * ((right_phase + REAR_PHASE_OFFSET) % 1.0))
                if right_active
                else 0.0
            )
            angles["rear_left_x"] = self._clamp_servo_angle(
                centers["rear_left_x"] + left_rear_factor * INVERSIONS["rear_left_x"] * rear_x_amp,
                "rear_left_x",
                web_limits,
            )
            angles["rear_right_x"] = self._clamp_servo_angle(
                centers["rear_right_x"] + right_rear_factor * INVERSIONS["rear_right_x"] * rear_x_amp,
                "rear_right_x",
                web_limits,
            )
        return angles

    def _center_angles(
        self,
        centers: dict[str, float],
        rear: bool,
        web_limits: dict[str, Any] | None,
    ) -> dict[str, float]:
        angles = {
            field: self._clamp_servo_angle(centers[field], field, web_limits)
            for field in FRONT_SERVO_FIELDS
        }
        if rear:
            angles.update(
                {
                    field: self._clamp_servo_angle(centers[field], field, web_limits)
                    for field in REAR_SERVO_FIELDS
                }
            )
        return angles

    def _advance_phases(
        self,
        dt: float,
        cycle_sec: float,
        drive_linked: bool,
        linked_speed_scale: float,
    ) -> tuple[bool, bool]:
        if drive_linked:
            target_speed = self._linked_drive_target_speed()
            alpha = self._smoothing_alpha(dt, SWIM_SPEED_SMOOTHING_SEC)
            self._linked_speed += (target_speed - self._linked_speed) * alpha
            if target_speed == 0.0 and abs(self._linked_speed) < SWIM_ACTIVE_EPSILON:
                self._linked_speed = 0.0
            active = self._linked_speed != 0.0 or target_speed != 0.0
            phase_delta = self._linked_speed * linked_speed_scale * dt / cycle_sec
            self._left_phase = (self._left_phase + phase_delta) % 1.0
            self._right_phase = self._left_phase
            return active, active

        phase_delta = dt / cycle_sec
        self._left_phase = (self._left_phase + phase_delta) % 1.0
        self._right_phase = (self._right_phase + phase_delta) % 1.0
        return True, True

    @staticmethod
    def _active_drive_speed(speed: float) -> float:
        value = max(-1.0, min(1.0, float(speed)))
        if abs(value) < SWIM_DRIVE_DEADBAND:
            return 0.0
        return value

    def _linked_drive_target_speed(self) -> float:
        left = max(-1.0, min(1.0, self._drive_left))
        right = max(-1.0, min(1.0, self._drive_right))
        magnitude = min(1.0, (abs(left) + abs(right)) / 2.0)
        if magnitude < SWIM_DRIVE_DEADBAND:
            return 0.0

        signed_average = (left + right) / 2.0
        if abs(signed_average) >= SWIM_DRIVE_DEADBAND:
            self._linked_direction = 1.0 if signed_average > 0.0 else -1.0
        return self._linked_direction * magnitude

    @staticmethod
    def _smoothing_alpha(dt: float, smoothing_sec: float) -> float:
        if dt <= 0.0:
            return 0.0
        if smoothing_sec <= 0.0:
            return 1.0
        return 1.0 - math.exp(-dt / smoothing_sec)

    def _front_flipper_angles(
        self,
        centers: dict[str, float],
        factors: tuple[float, float, float, float],
        x_amp: float,
        y_amp: float,
        web_limits: dict[str, Any] | None,
    ) -> dict[str, float]:
        left_x, left_y, right_x, right_y = factors
        return {
            "front_left_x": self._clamp_servo_angle(
                centers["front_left_x"] + left_x * INVERSIONS["front_left_x"] * x_amp,
                "front_left_x",
                web_limits,
            ),
            "front_left_y": self._clamp_servo_angle(
                centers["front_left_y"] + left_y * INVERSIONS["front_left_y"] * y_amp,
                "front_left_y",
                web_limits,
            ),
            "front_right_x": self._clamp_servo_angle(
                centers["front_right_x"] + right_x * INVERSIONS["front_right_x"] * x_amp,
                "front_right_x",
                web_limits,
            ),
            "front_right_y": self._clamp_servo_angle(
                centers["front_right_y"] + right_y * INVERSIONS["front_right_y"] * y_amp,
                "front_right_y",
                web_limits,
            ),
        }

    def _factors_at_phase(self, phase: float) -> tuple[float, float, float, float]:
        wrapped = phase % 1.0
        frames = KEYFRAMES[:-1]
        for index in range(len(frames)):
            phase_1, factors_1 = frames[index]
            phase_2, factors_2 = frames[(index + 1) % len(frames)]
            segment_end = phase_2 if phase_2 > phase_1 else phase_2 + 1.0
            sample_phase = wrapped if wrapped >= phase_1 else wrapped + 1.0
            if phase_1 <= sample_phase <= segment_end:
                local_t = (sample_phase - phase_1) / (segment_end - phase_1)
                phase_0, factors_0 = frames[index - 1]
                _phase_3, factors_3 = frames[(index + 2) % len(frames)]
                return tuple(
                    self._clamp_factor(
                        self._catmull_rom(
                            factors_0[item_index],
                            factors_1[item_index],
                            factors_2[item_index],
                            factors_3[item_index],
                            local_t,
                        )
                    )
                    for item_index in range(4)
                )
        return frames[0][1]

    @staticmethod
    def _catmull_rom(p0: float, p1: float, p2: float, p3: float, t: float) -> float:
        return 0.5 * (
            (2.0 * p1)
            + (-p0 + p2) * t
            + (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * t * t
            + (-p0 + 3.0 * p1 - 3.0 * p2 + p3) * t * t * t
        )

    @staticmethod
    def _clamp_factor(value: float) -> float:
        return max(-1.2, min(1.2, float(value)))

    def _clamp_servo_angle(
        self,
        angle: float,
        field_name: str | None = None,
        web_limits: dict[str, Any] | None = None,
    ) -> float:
        clamped = max(0.0, min(180.0, float(angle)))
        if field_name is None:
            return clamped
        field_limits = self._limit_for_field(field_name, web_limits)
        return max(field_limits["min"], min(field_limits["max"], clamped))

    def _apply_field_angles(self, field_angles: dict[str, float], dt: float | None = None) -> None:
        if dt is not None:
            field_angles = self._smooth_field_angles(field_angles, dt)
        servo_name_angles = {
            self._service.servo_name_by_field[field_name]: angle
            for field_name, angle in field_angles.items()
            if field_name in self._service.servo_name_by_field
        }
        self._service.controller.set_servo_angles(servo_name_angles)
        self._service._last_servo_angles_by_field.update(
            {
                field_name: angle
                for field_name, angle in field_angles.items()
                if field_name in self._service.servo_name_by_field
            }
        )

    def _smooth_field_angles(
        self,
        field_angles: dict[str, float],
        dt: float,
    ) -> dict[str, float]:
        alpha = self._smoothing_alpha(dt, SWIM_ANGLE_SMOOTHING_SEC)
        if alpha >= 1.0:
            self._last_field_angles.update(field_angles)
            return field_angles

        smoothed = {}
        for field_name, angle in field_angles.items():
            previous = self._last_field_angles.get(field_name, angle)
            smoothed[field_name] = previous + (angle - previous) * alpha
        self._last_field_angles.update(smoothed)
        return smoothed

    def _current_field_angles(self) -> dict[str, float]:
        return {
            field_name: float(
                self._service._last_servo_angles_by_field.get(
                    field_name,
                    self._service._home_angle_for_field(field_name),
                )
            )
            for field_name in FRONT_SERVO_FIELDS + REAR_SERVO_FIELDS
        }

    def _home_angles_by_field(self) -> dict[str, float]:
        return {
            field_name: self._service._home_angle_for_field(field_name)
            for field_name in FRONT_SERVO_FIELDS + REAR_SERVO_FIELDS
        }

    def _default_shared_amplitude(
        self,
        fields: tuple[str, ...],
        centers: dict[str, float],
        web_limits: dict[str, Any] | None,
    ) -> float:
        return min(
            self._safe_amplitude(field_name, centers[field_name], web_limits)
            for field_name in fields
        )

    def _safe_amplitude(
        self,
        field: str,
        center: float,
        web_limits: dict[str, Any] | None,
    ) -> float:
        limit = self._limit_for_field(field, web_limits)
        return max(0.0, min(center - limit["min"], limit["max"] - center))

    def _limit_for_field(
        self,
        field: str,
        web_limits: dict[str, Any] | None,
    ) -> dict[str, float]:
        if isinstance(web_limits, dict):
            servos = web_limits.get("servos") if isinstance(web_limits.get("servos"), dict) else {}
            servo = servos.get(field)
            if isinstance(servo, dict):
                try:
                    min_angle = float(servo.get("min", self._service._home_angle_for_field(field)))
                    max_angle = float(servo.get("max", self._service._home_angle_for_field(field)))
                    home_angle = float(servo.get("home", self._service._home_angle_for_field(field)))
                    if min_angle > max_angle:
                        min_angle, max_angle = max_angle, min_angle
                    home_angle = max(min_angle, min(max_angle, home_angle))
                    return {"min": min_angle, "max": max_angle, "home": home_angle}
                except (TypeError, ValueError):
                    pass
        servo_name = self._service.servo_name_by_field.get(field)
        if servo_name is None:
            return {"min": 0.0, "max": 180.0, "home": 90.0}
        servo_config = getattr(self._service.controller.config.servos, "servos", {}).get(servo_name)
        if servo_config is None:
            return {"min": 0.0, "max": 180.0, "home": 90.0}
        return {
            "min": float(servo_config.min_angle),
            "max": float(servo_config.max_angle),
            "home": float(servo_config.home_angle),
        }

    def _centers_from_limits(
        self,
        web_limits: dict[str, Any] | None,
        center_mode: str,
    ) -> dict[str, float]:
        center_mode = self._normalized_center_mode(center_mode)
        centers = {}
        for field in FRONT_SERVO_FIELDS + REAR_SERVO_FIELDS:
            limit = self._limit_for_field(field, web_limits)
            if center_mode == "range-mid":
                centers[field] = (limit["min"] + limit["max"]) / 2.0
            else:
                centers[field] = limit["home"]
        return centers

    @staticmethod
    def _normalized_center_mode(center_mode: str) -> str:
        normalized = str(center_mode or DEFAULTS["center_mode"]).strip().lower().replace("_", "-")
        if normalized not in ("home", "range-mid"):
            raise ValueError("center_mode must be 'home' or 'range-mid'")
        return normalized

    @staticmethod
    def _reached_cycle_limit(start_time: float, cycle_sec: float, cycles: float) -> bool:
        if cycles <= 0.0:
            return False
        return (time.monotonic() - start_time) >= cycle_sec * cycles
