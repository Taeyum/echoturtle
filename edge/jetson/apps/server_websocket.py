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


logger = logging.getLogger(__name__)
SendJson = Callable[[dict], Awaitable[None]]


@dataclass
class ClientSession:
    latest_control_seq: int = -1


async def websocket_handler(
    websocket,
    service: DriveControlService,
    telemetry: SensorTelemetryService,
    speaker_service: SpeakerService,
    *,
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
                service.stop_all()

    async def telemetry_loop():
        while True:
            await asyncio.sleep(telemetry_interval_s)
            try:
                async with telemetry_lock:
                    snapshot = await asyncio.to_thread(telemetry.read_snapshot)
                snapshot["actuators"] = service.status_payload()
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
            if await handle_message(message, send_json, service, speaker_service, session):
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
        service.stop_all()


async def handle_message(
    message: str,
    send_json: SendJson,
    service: DriveControlService,
    speaker_service: SpeakerService,
    session: ClientSession,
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

    service.apply_command(command)
    if command.seq is not None:
        session.latest_control_seq = command.seq
    return True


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
