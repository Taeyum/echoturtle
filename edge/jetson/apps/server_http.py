"""HTTP static file transport handlers for the robot control server."""

from __future__ import annotations

import asyncio
import json
import logging
import mimetypes
from pathlib import Path
from urllib.parse import unquote

import yaml

SERVO_LIMIT_STEP_DEG = 5.0


def build_http_handler(web_dir: Path, robot_config=None, motion_manager=None):
    async def http_handler(reader: asyncio.StreamReader, writer: asyncio.StreamWriter):
        peer = writer.get_extra_info("peername")
        try:
            request_line = await reader.readline()
            if not request_line:
                return

            parts = request_line.decode("iso-8859-1").strip().split()
            if len(parts) < 2:
                await write_response(writer, 400, b"Bad Request", "text/plain")
                return
            method = parts[0].upper()
            raw_path = parts[1]
            headers = await read_headers(reader)
            content_length = int(headers.get("content-length", "0") or "0")
            body = await reader.readexactly(content_length) if content_length > 0 else b""

            request_path = raw_path.split("?", 1)[0]
            if request_path == "/api/web-limits":
                await serve_web_limits_api(writer, method, body, robot_config=robot_config)
                return
            if request_path == "/api/swim":
                await serve_swim_api(writer, method, body, motion_manager=motion_manager)
                return

            if method != "GET":
                await write_response(writer, 405, b"Method Not Allowed", "text/plain")
                return
            await serve_web_path(writer, raw_path, web_dir)
        except Exception as exc:
            logging.getLogger(__name__).error("HTTP error peer=%s error=%s", peer, exc)
            if not writer.is_closing():
                await write_response(writer, 500, b"Internal Server Error", "text/plain")
        finally:
            writer.close()
            await writer.wait_closed()

    return http_handler


async def read_headers(reader: asyncio.StreamReader) -> dict[str, str]:
    headers: dict[str, str] = {}
    while True:
        header = await reader.readline()
        if header in (b"\r\n", b"\n", b""):
            break
        line = header.decode("iso-8859-1").strip()
        if ":" not in line:
            continue
        key, value = line.split(":", 1)
        headers[key.strip().lower()] = value.strip()
    return headers


async def serve_web_limits_api(
    writer: asyncio.StreamWriter,
    method: str,
    body: bytes,
    *,
    robot_config,
) -> None:
    if robot_config is None:
        await write_json(writer, 503, {"status": "error", "error": "Robot config is not available"})
        return
    if method == "GET":
        await write_json(writer, 200, web_limits_payload(robot_config))
        return
    if method != "POST":
        await write_json(writer, 405, {"status": "error", "error": "Method Not Allowed"})
        return
    try:
        payload = json.loads(body.decode("utf-8") or "{}")
        save_web_limits(robot_config, payload)
        await write_json(writer, 200, web_limits_payload(robot_config))
    except (json.JSONDecodeError, TypeError, ValueError) as exc:
        await write_json(writer, 400, {"status": "error", "error": str(exc)})


def web_limits_payload(robot_config) -> dict:
    control = robot_config.control
    web = control.get("web", {})
    if not isinstance(web, dict):
        web = {}
    limits = web.get("limits", {})
    if not isinstance(limits, dict):
        limits = {}
    return {
        "status": "ok",
        "profile": robot_config.profile,
        "robot_id": robot_config.robot_id,
        "config_path": str(robot_config.path),
        "limits": normalized_web_limits(limits),
    }


def save_web_limits(robot_config, payload: dict) -> None:
    if not isinstance(payload, dict):
        raise ValueError("Payload must be a JSON object")
    limits = payload.get("limits", payload)
    if not isinstance(limits, dict):
        raise ValueError("limits must be an object")

    data = robot_config.data
    control = data.setdefault("control", {})
    if not isinstance(control, dict):
        raise ValueError("control config must be an object")
    web = control.setdefault("web", {})
    if not isinstance(web, dict):
        raise ValueError("control.web must be an object")
    web["limits"] = normalized_web_limits(limits)

    robot_config.path.write_text(
        yaml.safe_dump(data, sort_keys=False, allow_unicode=True),
        encoding="utf-8",
    )


def normalized_web_limits(limits: dict) -> dict:
    drive = limits.get("drive", {})
    if not isinstance(drive, dict):
        drive = {}
    return {
        "mirrorMode": bool(limits.get("mirrorMode", True)),
        "drive": {
            "maxForward": _clamped_float(drive.get("maxForward", 0.5), 0.1, 1.0),
            "maxReverse": _clamped_float(drive.get("maxReverse", 0.5), 0.1, 1.0),
            "maxTurn": _clamped_float(drive.get("maxTurn", 0.5), 0.1, 1.0),
        },
        "servos": normalized_servo_limits(limits.get("servos", {})),
    }


def normalized_servo_limits(servos) -> dict:
    if not isinstance(servos, dict):
        servos = {}
    result: dict[str, dict[str, float]] = {}
    for field in (
        "head_x",
        "head_y",
        "front_left_x",
        "front_left_y",
        "front_right_x",
        "front_right_y",
        "rear_left_x",
        "rear_right_x",
    ):
        source = servos.get(field, {})
        if not isinstance(source, dict):
            source = {}
        min_angle = _clamped_stepped_float(
            source.get("min", 45),
            0.0,
            180.0,
            SERVO_LIMIT_STEP_DEG,
        )
        max_angle = _clamped_stepped_float(
            source.get("max", 135),
            0.0,
            180.0,
            SERVO_LIMIT_STEP_DEG,
        )
        if min_angle > max_angle:
            min_angle, max_angle = max_angle, min_angle
        home_angle = _clamped_stepped_float(
            source.get("home", 90),
            min_angle,
            max_angle,
            SERVO_LIMIT_STEP_DEG,
        )
        result[field] = {
            "min": min_angle,
            "max": max_angle,
            "home": home_angle,
        }
    return result


def _clamped_float(value, minimum: float, maximum: float) -> float:
    number = float(value)
    return max(minimum, min(maximum, number))


def _clamped_stepped_float(value, minimum: float, maximum: float, step: float) -> float:
    number = _clamped_float(value, minimum, maximum)
    stepped = int(number / step + 0.5) * step
    return _clamped_float(stepped, minimum, maximum)


async def serve_web_path(writer: asyncio.StreamWriter, raw_path: str, web_dir: Path) -> None:
    path = unquote(raw_path.split("?", 1)[0])
    if path in ("", "/"):
        path = "/index.html"

    relative_path = path.lstrip("/")
    root = web_dir.resolve()
    file_path = (root / relative_path).resolve()
    if not file_path.is_relative_to(root) or not file_path.is_file():
        await write_response(writer, 404, b"Not Found", "text/plain")
        return

    content_type = mimetypes.guess_type(file_path.name)[0] or "application/octet-stream"
    await write_response(writer, 200, file_path.read_bytes(), content_type)


async def write_json(writer: asyncio.StreamWriter, status: int, payload: dict) -> None:
    body = json.dumps(payload, separators=(",", ":")).encode("utf-8")
    await write_response(writer, status, body, "application/json")


async def serve_swim_api(
    writer: asyncio.StreamWriter,
    method: str,
    body: bytes,
    *,
    motion_manager,
) -> None:
    if motion_manager is None:
        await write_json(writer, 503, {"status": "error", "error": "Swim motion manager is unavailable"})
        return
    if method == "GET":
        await write_json(writer, 200, {"status": "ok", "motion": motion_manager.status_payload()})
        return
    if method != "POST":
        await write_json(writer, 405, {"status": "error", "error": "Method Not Allowed"})
        return
    try:
        payload = json.loads(body.decode("utf-8") or "{}")
    except (json.JSONDecodeError, TypeError, ValueError) as exc:
        await write_json(writer, 400, {"status": "error", "error": str(exc)})
        return

    action = str(payload.get("action") or "").strip().lower()
    if not action:
        await write_json(writer, 400, {"status": "error", "error": "action is required"})
        return

    try:
        limits = payload.get("limits")
        if action in ("start", "swim_start"):
            params = payload.get("params", {}) or {}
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
        elif action in ("stop", "swim_stop"):
            motion_manager.stop_swim()
        else:
            await write_json(writer, 400, {"status": "error", "error": f"Unsupported action: {action}"})
            return
    except (TypeError, ValueError, RuntimeError) as exc:
        await write_json(writer, 400, {"status": "error", "error": str(exc)})
        return

    await write_json(writer, 200, {"status": "ok", "motion": motion_manager.status_payload()})


async def write_response(
    writer: asyncio.StreamWriter,
    status: int,
    body: bytes,
    content_type: str,
) -> None:
    reason = {
        200: "OK",
        400: "Bad Request",
        404: "Not Found",
        405: "Method Not Allowed",
        503: "Service Unavailable",
        500: "Internal Server Error",
    }.get(status, "OK")
    headers = (
        f"HTTP/1.1 {status} {reason}\r\n"
        f"Content-Length: {len(body)}\r\n"
        f"Content-Type: {content_type}; charset=utf-8\r\n"
        "Cache-Control: no-store\r\n"
        "Connection: close\r\n"
        "\r\n"
    ).encode("ascii")
    writer.write(headers + body)
    await writer.drain()
