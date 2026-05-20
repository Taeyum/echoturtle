import asyncio
import errno
import logging
import os
from pathlib import Path
import socket
import sys

import websockets

# Add parent directory to path for imports.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../.."))

try:
    from jetson.libs.services import RobotRuntime
    from jetson.apps.server_http import build_http_handler
    from jetson.apps.server_websocket import websocket_handler
    from jetson.apps.server_motion import SwimMotionManager
    from jetson.apps.server_actions import RobotActionManager
except ModuleNotFoundError as exc:
    if exc.name == "board":
        raise SystemExit(
            "Missing Python package 'board'. Run this app with the virtualenv interpreter, for example:\n"
            "  sudo .venv/bin/python jetson/apps/server.py"
        ) from exc
    raise
except RuntimeError as exc:
    if "Jetson.GPIO" in str(exc) or "/dev/gpiochip" in str(exc):
        raise SystemExit(
            "Jetson.GPIO access failed. Run this app with GPIO permissions, for example:\n"
            "  sudo .venv/bin/python jetson/apps/server.py"
        ) from exc
    raise


LOG_LEVEL = os.getenv("LOG_LEVEL", "INFO").upper()
logging.basicConfig(
    level=getattr(logging, LOG_LEVEL, logging.INFO),
    format="[%(levelname)s] %(message)s",
)
logger = logging.getLogger(__name__)
APP_DIR = Path(__file__).resolve().parent
WEB_DIR = APP_DIR / "web"


class WebSocketHandshakeNoiseFilter(logging.Filter):
    def filter(self, record: logging.LogRecord) -> bool:
        message = record.getMessage()
        return not (
            "connection rejected" in message
            or "opening handshake failed" in message
        )


for logger_name in ("websockets.server", "websockets.asyncio.server"):
    logging.getLogger(logger_name).addFilter(WebSocketHandshakeNoiseFilter())


def get_local_ip() -> str:
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
            sock.connect(("8.8.8.8", 80))
            return sock.getsockname()[0]
    except OSError:
        return "127.0.0.1"


def _env_optional_bool(name: str) -> bool | None:
    value = os.getenv(name)
    if value is None:
        return None
    return value.strip().lower() in ("1", "true", "yes", "on")


async def main():
    logger.info("RUNTIME loading robot config")
    config_path = os.getenv("ROBOT_CONFIG")
    runtime = RobotRuntime.from_config_path(
        config_path=config_path,
        telemetry_imu_enabled=_env_optional_bool("TELEMETRY_IMU"),
        telemetry_gps_enabled=_env_optional_bool("TELEMETRY_GPS"),
        telemetry_encoder_enabled=_env_optional_bool("TELEMETRY_ENCODER"),
        control_servo_enabled=_env_optional_bool("CONTROL_SERVO"),
    )
    logger.info("RUNTIME setup starting")
    service = runtime.drive
    speaker_service = runtime.speaker
    telemetry = runtime.telemetry
    telemetry_lock = asyncio.Lock()
    runtime.setup()
    logger.info("RUNTIME setup complete")

    motion_manager = SwimMotionManager(service)
    action_manager = RobotActionManager(service, speaker_service, motion_manager)
    host = os.getenv("HOST", runtime.server.host)
    port = int(os.getenv("PORT", str(runtime.server.ws_port)))
    web_port = int(os.getenv("WEB_PORT", str(runtime.server.web_port)))

    try:
        http_server = await asyncio.start_server(
            build_http_handler(
                WEB_DIR,
                runtime.robot_config,
                motion_manager=motion_manager,
            ),
            host,
            web_port,
        )
        async with http_server, websockets.serve(
            lambda websocket: websocket_handler(
                websocket,
                service,
                telemetry,
                speaker_service,
                motion_manager=motion_manager,
                action_manager=action_manager,
                robot_config=runtime.robot_config,
                heartbeat_timeout_s=runtime.server.heartbeat_timeout_s,
                watchdog_interval_s=runtime.server.watchdog_interval_s,
                telemetry_interval_s=runtime.server.telemetry_interval_s,
                telemetry_lock=telemetry_lock,
            ),
            host,
            port,
        ):
            local_ip = get_local_ip()
            logger.info("WEBSOCKET ws://%s:%s started", host, port)
            logger.info("WEBSOCKET endpoint ws://%s:%s", local_ip, port)
            logger.info("CONTROL PAGE http://%s:%s", local_ip, web_port)
            await asyncio.Future()
    except OSError as exc:
        if exc.errno == errno.EADDRINUSE:
            logger.error("Port is already in use: %s", exc)
            raise SystemExit(1) from exc
        raise
    finally:
        try:
            runtime.cleanup()
        except Exception as exc:
            logger.error("RUNTIME cleanup failed error=%s", exc)
        logger.info("SERVER stopped")


if __name__ == "__main__":
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        logger.info("INTERRUPT server stopped by user")
