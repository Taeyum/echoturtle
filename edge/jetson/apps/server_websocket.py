"""WebSocket transport handlers for the robot control server."""

from __future__ import annotations

import asyncio
import json
import logging
from dataclasses import dataclass
from typing import Awaitable, Callable

import websockets

from jetson.libs.services.audio import SpeakerService
from jetson.libs.services.control import ControlCommand, DriveControlService
from jetson.libs.services.telemetry import SensorTelemetryService
from jetson.apps.server_http import web_limits_payload
from jetson.apps.server_actions import RobotActionManager
from jetson.apps.server_motion import SwimMotionManager


logger = logging.getLogger(__name__)
SendJson = Callable[[dict], Awaitable[None]]
SWIM_SERVO_FIELDS = (
    "front_left_x",
    "front_left_y",
    "front_right_x",
    "front_right_y",
    "rear_left_x",
    "rear_right_x",
)


@dataclass
class ClientSession:
    latest_control_seq: int = -1


async def websocket_handler(
    websocket,
    service: DriveControlService,
    telemetry: SensorTelemetryService,
    speaker_service: SpeakerService,
    *,
    motion_manager: SwimMotionManager | None = None,
    action_manager: RobotActionManager | None = None,
    robot_config=None,
    heartbeat_timeout_s: float,
    watchdog_interval_s: float,
    telemetry_interval_s: float,
    telemetry_lock: asyncio.Lock,
) -> None:
    logger.info("CONNECT %s", websocket.remote_address)
    loop = asyncio.get_running_loop()
    last_seen_at = loop.time()
    timed_out = False
    session = ClientSession()
    send_lock = asyncio.Lock()

    async def send_json(payload: dict):
        async with send_lock:
            await websocket.send(json.dumps(payload, separators=(",", ":")))

    async def watchdog():
        nonlocal timed_out
        while True:
            await asyncio.sleep(watchdog_interval_s)
            if timed_out:
                continue
            elapsed = loop.time() - last_seen_at
            if elapsed >= heartbeat_timeout_s:
                timed_out = True
                logger.warning(
                    "WATCHDOG timeout peer=%s elapsed=%.2fs; stopping actuators",
                    websocket.remote_address,
                    elapsed,
                )
                if motion_manager is not None:
                    motion_manager.stop_swim()
                if action_manager is not None:
                    await action_manager.stop_current(wait=True)
                service.stop_all()

    async def telemetry_loop():
        while True:
            await asyncio.sleep(telemetry_interval_s)
            try:
                async with telemetry_lock:
                    snapshot = await asyncio.to_thread(telemetry.read_snapshot)
                snapshot["actuators"] = service.status_payload()
                if motion_manager is not None:
                    snapshot["motion"] = motion_manager.status_payload()
                if action_manager is not None:
                    snapshot["action"] = action_manager.status_payload()
                snapshot["speaker"] = await asyncio.to_thread(speaker_service.status_payload)
                if robot_config is not None:
                    snapshot["web_limits"] = web_limits_payload(robot_config)["limits"]
                await send_json(snapshot)
            except websockets.exceptions.ConnectionClosed:
                return
            except Exception as exc:
                logger.error("TELEMETRY send failed peer=%s error=%s", websocket.remote_address, exc)
                return

    watchdog_task = asyncio.create_task(watchdog())
    telemetry_task = asyncio.create_task(telemetry_loop())
    try:
        async for message in websocket:
            if await handle_message(
                message,
                send_json,
                service,
                speaker_service,
                session,
                motion_manager,
                action_manager,
            ):
                last_seen_at = loop.time()
                timed_out = False
    except websockets.exceptions.ConnectionClosed:
        logger.info("DISCONNECT %s", websocket.remote_address)
    finally:
        for task in (watchdog_task, telemetry_task):
            task.cancel()
            try:
                await task
            except asyncio.CancelledError:
                pass
        logger.info("SESSION cleanup for %s", websocket.remote_address)
        if motion_manager is not None:
            motion_manager.stop_swim()
        if action_manager is not None:
            await action_manager.stop_current(wait=True)
        service.stop_all()


async def handle_message(
    message: str,
    send_json: SendJson,
    service: DriveControlService,
    speaker_service: SpeakerService,
    session: ClientSession,
    motion_manager: SwimMotionManager | None,
    action_manager: RobotActionManager | None,
) -> bool:
    logger.debug("RECV raw=%s", message)
    try:
        data = json.loads(message)
    except json.JSONDecodeError as exc:
        logger.error("JSON decode failed: %s", exc)
        return False

    if data.get("type") == "heartbeat":
        logger.debug(
            "HEARTBEAT ts=%s last_control_seq=%s",
            data.get("timestamp"),
            data.get("last_control_seq"),
        )
        return True

    if data.get("type") == "speaker":
        action = str(data.get("action") or "").strip().lower()
        ok = False
        payload = {"status": "error", "error": f"Unsupported speaker action: {action}"}
        if action == "status":
            payload = await asyncio.to_thread(speaker_service.status_payload, force=True)
            ok = payload.get("status") == "ok"
        elif action == "connect":
            result = await asyncio.to_thread(
                speaker_service.connect,
                pair=_env_bool_like(data.get("pair"), False),
                ensure_default_sink=_env_optional_bool_like(data.get("set_default_sink")),
            )
            ok = result.ok
            payload = result.payload
        elif action == "play_wav":
            sound_path = str(data.get("sound_path") or "").strip()
            if not sound_path:
                payload = {"status": "error", "error": "sound_path is required for play_wav"}
            else:
                warmup = _env_bool_like(data.get("warmup"), True)
                ok = True
                payload = {
                    "status": "ok",
                    "error": None,
                    "message": "playback started",
                    "requested_wav": sound_path,
                }
                asyncio.create_task(
                    _run_speaker_playback(
                        send_json,
                        speaker_service,
                        sound_path=sound_path,
                        warmup=warmup,
                    )
                )
        elif action == "play_action":
            action_name = str(data.get("sound_action") or "").strip()
            if not action_name:
                payload = {"status": "error", "error": "sound_action is required for play_action"}
            else:
                warmup = _env_bool_like(data.get("warmup"), True)
                ok = True
                payload = {
                    "status": "ok",
                    "error": None,
                    "message": "action playback started",
                    "requested_action": action_name,
                }
                asyncio.create_task(
                    _run_speaker_action_playback(
                        send_json,
                        speaker_service,
                        action_name=action_name,
                        warmup=warmup,
                    )
                )

        await send_json(
            {
                "type": "speaker_ack",
                "action": action,
                "ok": ok,
                "speaker": payload,
            }
        )
        return True

    if data.get("type") == "action":
        action_name = str(data.get("action") or data.get("name") or "").strip()
        ok = False
        payload: dict[str, object] = {"status": "error", "error": "Action manager is unavailable"}
        if action_manager is not None:
            if not action_name:
                payload = {"status": "error", "error": "action is required"}
            else:
                try:
                    payload = await action_manager.start_action(
                        action_name,
                        web_limits=data.get("limits"),
                    )
                    ok = True
                    task = action_manager.current_task()
                    if task is not None:
                        asyncio.create_task(
                            _send_action_done_ack(
                                send_json,
                                action_manager,
                                action_name=action_name,
                                task=task,
                            )
                        )
                except (KeyError, TypeError, ValueError, RuntimeError) as exc:
                    payload = {
                        "status": "error",
                        "error": str(exc),
                        "available_actions": action_manager.status_payload().get("available_actions", {}),
                    }

        await send_json(
            {
                "type": "action_ack",
                "action": action_name,
                "ok": ok,
                "action_status": payload,
            }
        )
        return True

    if data.get("type") == "motion":
        action = str(data.get("action") or "").strip().lower()
        ok = False
        payload: dict[str, object] = {"status": "error", "error": f"Unsupported motion action: {action}"}
        if motion_manager is None:
            payload = {"status": "error", "error": "Motion manager is unavailable"}
        else:
            if action in ("status",):
                payload = {"status": "ok", "motion": motion_manager.status_payload()}
                ok = True
            elif action in ("start", "swim_start"):
                params = data.get("params", {}) or {}
                limits = data.get("limits")
                try:
                    await motion_manager.start_swim(
                        cycle_sec=float(params.get("cycle_sec", 3.0)),
                        center_mode=str(params.get("center_mode", "range-mid")),
                        prepare_sec=float(params.get("prepare_sec", 3.0)),
                        update_hz=float(params.get("update_hz", 60.0)),
                        rear=bool(params.get("rear", True)),
                        home_on_exit=bool(params.get("home_on_exit", True)),
                        cycles=float(params.get("cycles", 0.0)),
                        drive_linked=bool(params.get("drive_linked", False)),
                        linked_speed_scale=float(params.get("linked_speed_scale", 2.8)),
                        web_limits=limits,
                    )
                    payload = {"status": "ok", "motion": motion_manager.status_payload()}
                    ok = True
                except (TypeError, ValueError, RuntimeError) as exc:
                    payload = {"status": "error", "error": str(exc)}
            elif action in ("stop", "swim_stop"):
                motion_manager.stop_swim()
                payload = {"status": "ok", "motion": motion_manager.status_payload()}
                ok = True

        await send_json(
            {
                "type": "motion_ack",
                "action": action,
                "ok": ok,
                "motion": payload,
            }
        )
        return True

    try:
        seq = _optional_int(data.get("seq"))
    except (TypeError, ValueError) as exc:
        logger.error("Invalid control seq: %s", exc)
        return False
    if seq is not None and seq <= session.latest_control_seq:
        logger.debug(
            "IGNORE stale control seq=%s latest=%s",
            seq,
            session.latest_control_seq,
        )
        return True

    try:
        command = ControlCommand.from_payload(data)
    except (TypeError, ValueError) as exc:
        logger.error("JSON parsing failed: %s", exc)
        return False

    if command is None:
        logger.debug("IGNORE non-control message=%s", data)
        return False

    swim_control = _swim_control_from_data(data)
    swim_enabled = bool(swim_control and _env_bool_like(swim_control.get("enabled"), False))
    if motion_manager is not None:
        if swim_enabled:
            _clear_swim_servo_fields(command)
            try:
                await _ensure_linked_swim(motion_manager, swim_control)
            except (TypeError, ValueError, RuntimeError) as exc:
                await send_json(
                    {
                        "type": "motion_ack",
                        "action": "swim_link",
                        "ok": False,
                        "motion": {"status": "error", "error": str(exc)},
                    }
                )
                return False
            motion_manager.set_drive(command.motors.left, command.motors.right)
        elif motion_manager.is_running():
            motion_manager.stop_swim()

    service.apply_command(command)
    if command.seq is not None:
        session.latest_control_seq = command.seq
    return True


async def _ensure_linked_swim(
    motion_manager: SwimMotionManager,
    swim_control: dict,
) -> None:
    if motion_manager.is_drive_linked():
        return
    if motion_manager.is_running():
        motion_manager.stop_swim()
        await motion_manager.wait_stopped(timeout=0.25)

    params = swim_control.get("params", {})
    if not isinstance(params, dict):
        params = {}
    limits = swim_control.get("limits")
    await motion_manager.start_swim(
        cycle_sec=float(params.get("cycle_sec", 3.0)),
        center_mode=str(params.get("center_mode", "range-mid")),
        prepare_sec=float(params.get("prepare_sec", 0.0)),
        update_hz=float(params.get("update_hz", 60.0)),
        rear=_env_bool_like(params.get("rear"), True),
        home_on_exit=_env_bool_like(params.get("home_on_exit"), False),
        cycles=float(params.get("cycles", 0.0)),
        drive_linked=True,
        linked_speed_scale=float(params.get("linked_speed_scale", 2.8)),
        web_limits=limits,
    )


def _clear_swim_servo_fields(command: ControlCommand) -> None:
    for field_name in SWIM_SERVO_FIELDS:
        setattr(command.servos, field_name, None)


def _swim_control_from_data(data: dict) -> dict | None:
    motion = data.get("motion")
    if isinstance(motion, dict):
        swim = motion.get("swim")
        if isinstance(swim, dict):
            return swim
    swim = data.get("swim")
    if isinstance(swim, dict):
        return swim
    return None


def _optional_int(value) -> int | None:
    if value is None:
        return None
    return int(value)


def _env_bool_like(value, default: bool) -> bool:
    if value is None:
        return default
    if isinstance(value, bool):
        return value
    return str(value).strip().lower() in ("1", "true", "yes", "on")


def _env_optional_bool_like(value) -> bool | None:
    if value is None:
        return None
    if isinstance(value, bool):
        return value
    return str(value).strip().lower() in ("1", "true", "yes", "on")


async def _run_speaker_playback(
    send_json: SendJson,
    speaker_service: SpeakerService,
    *,
    sound_path: str,
    warmup: bool,
) -> None:
    try:
        result = await asyncio.to_thread(speaker_service.play_wav, sound_path, warmup=warmup)
        if result.payload.get("status") == "superseded":
            return
        await send_json(
            {
                "type": "speaker_ack",
                "action": "play_wav_done",
                "ok": result.ok,
                "speaker": result.payload,
            }
        )
    except websockets.exceptions.ConnectionClosed:
        return
    except Exception as exc:
        logger.error("SPEAKER playback task failed error=%s", exc)


async def _send_action_done_ack(
    send_json: SendJson,
    action_manager: RobotActionManager,
    *,
    action_name: str,
    task: asyncio.Task[None],
) -> None:
    try:
        await task
        if action_manager.current_task() is not task:
            return
        payload = action_manager.status_payload()
        result_status = payload.get("last_result", {}).get("status")
        await send_json(
            {
                "type": "action_ack",
                "action": action_name,
                "ok": result_status == "ok",
                "action_status": payload,
            }
        )
    except websockets.exceptions.ConnectionClosed:
        return
    except asyncio.CancelledError:
        return
    except Exception as exc:
        logger.error("ACTION done ack task failed error=%s", exc)


async def _run_speaker_action_playback(
    send_json: SendJson,
    speaker_service: SpeakerService,
    *,
    action_name: str,
    warmup: bool,
) -> None:
    try:
        result = await asyncio.to_thread(speaker_service.play_action, action_name, warmup=warmup)
        if result.payload.get("status") == "superseded":
            return
        await send_json(
            {
                "type": "speaker_ack",
                "action": "play_action_done",
                "ok": result.ok,
                "speaker": result.payload,
            }
        )
    except websockets.exceptions.ConnectionClosed:
        return
    except Exception as exc:
        logger.error("SPEAKER action playback task failed error=%s", exc)
