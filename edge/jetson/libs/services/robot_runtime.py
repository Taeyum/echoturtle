"""RobotRuntime service composition skeleton."""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path

from jetson.libs.config import RobotConfig, load_robot_config
from jetson.libs.services.audio import SpeakerService
from jetson.libs.services.control import DriveControlService
from jetson.libs.services.control.controller_factory import build_combined_drive_controller
from jetson.libs.services.power import RelayService
from jetson.libs.services.telemetry import SensorTelemetryService


@dataclass(frozen=True)
class RuntimeServerConfig:
    host: str
    ws_port: int
    web_port: int
    heartbeat_timeout_s: float
    watchdog_interval_s: float
    telemetry_interval_s: float


@dataclass
class RobotRuntime:
    robot_config: RobotConfig
    server: RuntimeServerConfig
    drive: DriveControlService
    telemetry: SensorTelemetryService
    speaker: SpeakerService
    relay: RelayService

    @classmethod
    def from_config_path(
        cls,
        config_path: str | Path | None = None,
        *,
        telemetry_imu_enabled: bool | None = None,
        telemetry_gps_enabled: bool | None = None,
        telemetry_encoder_enabled: bool | None = None,
        control_servo_enabled: bool | None = None,
    ) -> "RobotRuntime":
        robot_config = load_robot_config(config_path)
        controller = build_combined_drive_controller(
            robot_config,
            servo_enabled=control_servo_enabled,
        )
        drive = DriveControlService.from_robot_config(controller, robot_config)
        telemetry = SensorTelemetryService.from_robot_config(
            robot_config,
            imu_enabled=telemetry_imu_enabled,
            gps_enabled=telemetry_gps_enabled,
            encoder_enabled=telemetry_encoder_enabled,
        )
        speaker = SpeakerService.from_robot_config(robot_config)
        relay = RelayService.from_robot_config(robot_config)
        server = _load_server_config(robot_config)
        return cls(
            robot_config=robot_config,
            server=server,
            drive=drive,
            telemetry=telemetry,
            speaker=speaker,
            relay=relay,
        )

    def setup(self) -> None:
        self.drive.setup()
        self.relay.setup()

    def stop_all(self) -> None:
        self.drive.stop_all()
        self.relay.off()
        self.speaker.stop_playback()

    def cleanup(self) -> None:
        try:
            self.stop_all()
        finally:
            errors: list[Exception] = []
            for fn in (
                self.telemetry.cleanup,
                self.speaker.cleanup,
                self.relay.cleanup,
                self.drive.cleanup,
            ):
                try:
                    fn()
                except Exception as exc:
                    errors.append(exc)
            if errors:
                raise RuntimeError(f"Runtime cleanup failed with {len(errors)} error(s): {errors}")


def _load_server_config(robot_config: RobotConfig) -> RuntimeServerConfig:
    runtime_cfg = robot_config.runtime
    server_cfg = runtime_cfg.get("server", {})
    watchdog_cfg = runtime_cfg.get("watchdog", {})
    telemetry_cfg = runtime_cfg.get("telemetry", {})
    if not isinstance(server_cfg, dict):
        server_cfg = {}
    if not isinstance(watchdog_cfg, dict):
        watchdog_cfg = {}
    if not isinstance(telemetry_cfg, dict):
        telemetry_cfg = {}

    return RuntimeServerConfig(
        host=str(server_cfg.get("host", "0.0.0.0")),
        ws_port=int(server_cfg.get("ws_port", 8765)),
        web_port=int(server_cfg.get("web_port", 8080)),
        heartbeat_timeout_s=float(watchdog_cfg.get("heartbeat_timeout_s", 2.0)),
        watchdog_interval_s=float(watchdog_cfg.get("interval_s", 0.2)),
        telemetry_interval_s=float(telemetry_cfg.get("publish_interval_s", 0.5)),
    )
