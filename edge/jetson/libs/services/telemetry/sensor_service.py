"""Telemetry aggregation service for runtime monitoring."""

from __future__ import annotations

from dataclasses import asdict
import multiprocessing as mp
from queue import Empty
import time

from jetson.libs.config import RobotConfig


def _queue_put_latest(queue: mp.Queue, payload: dict) -> None:
    try:
        queue.put_nowait(payload)
        return
    except Exception:
        pass

    # Keep only the newest sample if the queue is full.
    while True:
        try:
            queue.get_nowait()
        except Exception:
            break
    try:
        queue.put_nowait(payload)
    except Exception:
        pass


def _imu_worker(queue: mp.Queue, stop_event: mp.Event, poll_interval_s: float) -> None:
    try:
        from jetson.libs.control import BNO085Driver
    except Exception as exc:
        _queue_put_latest(queue, {"status": "error", "error": f"{type(exc).__name__}: {exc}"})
        return

    try:
        with BNO085Driver() as driver:
            while not stop_event.is_set():
                try:
                    sample = driver.read_sample()
                    _queue_put_latest(queue, {"status": "ok", **asdict(sample)})
                except Exception as exc:
                    _queue_put_latest(queue, {"status": "error", "error": f"{type(exc).__name__}: {exc}"})
                stop_event.wait(max(0.001, float(poll_interval_s)))
    except Exception as exc:
        _queue_put_latest(queue, {"status": "error", "error": f"{type(exc).__name__}: {exc}"})


def _encoder_worker(queue: mp.Queue, stop_event: mp.Event, poll_interval_s: float) -> None:
    try:
        from jetson.libs.control import DualMotorEncoderDriver
    except Exception as exc:
        _queue_put_latest(queue, {"status": "error", "error": f"{type(exc).__name__}: {exc}"})
        return

    try:
        with DualMotorEncoderDriver() as driver:
            while not stop_event.is_set():
                try:
                    left, right = driver.get_snapshots()
                    _queue_put_latest(
                        queue,
                        {
                            "status": "ok",
                            "left": {
                                "count": left[0],
                                "state": left[1],
                                "invalid_transitions": left[2],
                            },
                            "right": {
                                "count": right[0],
                                "state": right[1],
                                "invalid_transitions": right[2],
                            },
                        },
                    )
                except Exception as exc:
                    _queue_put_latest(queue, {"status": "error", "error": f"{type(exc).__name__}: {exc}"})
                stop_event.wait(max(0.001, float(poll_interval_s)))
    except Exception as exc:
        _queue_put_latest(queue, {"status": "error", "error": f"{type(exc).__name__}: {exc}"})


class _SensorWorker:
    def __init__(
        self,
        name: str,
        target,
        *,
        queue_size: int = 8,
        join_timeout_s: float = 1.0,
        target_args: tuple = (),
    ):
        self.name = name
        self.target = target
        self.queue_size = max(1, int(queue_size))
        self.join_timeout_s = max(0.1, float(join_timeout_s))
        self.target_args = target_args
        self.process: mp.Process | None = None
        self.stop_event: mp.Event | None = None
        self.queue: mp.Queue | None = None
        self.latest: dict | None = None

    def start(self) -> None:
        if self.process is not None and self.process.is_alive():
            return

        self.stop_event = mp.Event()
        self.queue = mp.Queue(maxsize=self.queue_size)
        self.process = mp.Process(
            name=f"telemetry-{self.name}",
            target=self.target,
            args=(self.queue, self.stop_event, *self.target_args),
            daemon=True,
        )
        self.process.start()

    def read_latest(self) -> dict | None:
        if self.queue is None:
            return self.latest

        while True:
            try:
                self.latest = self.queue.get_nowait()
            except Empty:
                break
            except Exception:
                break
        return self.latest

    def stop(self) -> None:
        if self.stop_event is not None:
            self.stop_event.set()

        if self.process is not None:
            self.process.join(timeout=self.join_timeout_s)
            if self.process.is_alive():
                self.process.terminate()
                self.process.join(timeout=self.join_timeout_s)

        if self.queue is not None:
            try:
                self.queue.close()
            except Exception:
                pass

        self.process = None
        self.stop_event = None
        self.queue = None


class SensorTelemetryService:
    def __init__(
        self,
        *,
        imu_enabled: bool = True,
        gps_enabled: bool = True,
        encoder_enabled: bool = True,
        imu_poll_interval_s: float = 0.05,
        encoder_poll_interval_s: float = 0.02,
        gps_host: str = "127.0.0.1",
        gps_port: int = 2947,
        gps_timeout_s: float = 0.2,
        worker_queue_size: int = 8,
        worker_join_timeout_s: float = 1.0,
    ):
        self.imu_enabled = imu_enabled
        self.gps_enabled = gps_enabled
        self.encoder_enabled = encoder_enabled
        self.gps_host = gps_host
        self.gps_port = gps_port
        self.gps_timeout_s = gps_timeout_s
        self._gps = None
        self._errors = {}
        self._imu_worker = (
            _SensorWorker(
                "imu",
                _imu_worker,
                queue_size=worker_queue_size,
                join_timeout_s=worker_join_timeout_s,
                target_args=(imu_poll_interval_s,),
            )
            if imu_enabled
            else None
        )
        self._encoder_worker = (
            _SensorWorker(
                "encoder",
                _encoder_worker,
                queue_size=worker_queue_size,
                join_timeout_s=worker_join_timeout_s,
                target_args=(encoder_poll_interval_s,),
            )
            if encoder_enabled
            else None
        )
        if self._imu_worker is not None:
            self._imu_worker.start()
        if self._encoder_worker is not None:
            self._encoder_worker.start()

    @classmethod
    def from_robot_config(
        cls,
        robot_config: RobotConfig,
        *,
        imu_enabled: bool | None = None,
        gps_enabled: bool | None = None,
        encoder_enabled: bool | None = None,
    ) -> "SensorTelemetryService":
        telemetry_cfg = robot_config.telemetry
        imu_cfg = telemetry_cfg.get("imu", {})
        gps_cfg = telemetry_cfg.get("gps", {})
        encoder_cfg = telemetry_cfg.get("encoder", {})
        worker_cfg = telemetry_cfg.get("worker", {})
        if not isinstance(imu_cfg, dict):
            imu_cfg = {}
        if not isinstance(gps_cfg, dict):
            gps_cfg = {}
        if not isinstance(encoder_cfg, dict):
            encoder_cfg = {}
        if not isinstance(worker_cfg, dict):
            worker_cfg = {}

        resolved_imu_enabled = bool(imu_cfg.get("enabled", True)) if imu_enabled is None else imu_enabled
        resolved_gps_enabled = bool(gps_cfg.get("enabled", True)) if gps_enabled is None else gps_enabled
        resolved_encoder_enabled = bool(encoder_cfg.get("enabled", True)) if encoder_enabled is None else encoder_enabled

        return cls(
            imu_enabled=resolved_imu_enabled,
            gps_enabled=resolved_gps_enabled,
            encoder_enabled=resolved_encoder_enabled,
            imu_poll_interval_s=float(imu_cfg.get("poll_interval_s", 0.05)),
            encoder_poll_interval_s=float(encoder_cfg.get("poll_interval_s", 0.02)),
            gps_host=str(gps_cfg.get("host", "127.0.0.1")),
            gps_port=int(gps_cfg.get("port", 2947)),
            gps_timeout_s=float(gps_cfg.get("timeout_s", 0.2)),
            worker_queue_size=int(worker_cfg.get("queue_size", 8)),
            worker_join_timeout_s=float(worker_cfg.get("join_timeout_s", 1.0)),
        )

    def read_snapshot(self) -> dict:
        return {
            "type": "telemetry",
            "timestamp": int(time.time() * 1000),
            "imu": self._read_imu(),
            "gps": self._read_gps(),
            "encoder": self._read_encoder(),
        }

    def cleanup(self):
        if self._imu_worker is not None:
            self._imu_worker.stop()
        if self._encoder_worker is not None:
            self._encoder_worker.stop()

        if self._gps is None:
            return
        try:
            self._gps.cleanup()
        except Exception as exc:
            self._errors["gps"] = str(exc)

    def _read_imu(self) -> dict:
        if not self.imu_enabled or self._imu_worker is None:
            return self._disabled("imu")

        latest = self._imu_worker.read_latest()
        if latest is not None:
            return latest
        return {"status": "error", "error": "waiting for first sample"}

    def _read_gps(self) -> dict:
        if not self.gps_enabled:
            return self._disabled("gps")
        try:
            if self._gps is None:
                from jetson.libs.control import GPSConfig, GPSDriver

                self._gps = GPSDriver(
                    GPSConfig(
                        host=self.gps_host,
                        port=self.gps_port,
                        timeout=self.gps_timeout_s,
                    )
                )
            sample = self._gps.read_sample()
            self._errors.pop("gps", None)
            return {"status": "ok", **asdict(sample)}
        except Exception as exc:
            self._errors["gps"] = str(exc)
            return self._error("gps")

    def _read_encoder(self) -> dict:
        if not self.encoder_enabled or self._encoder_worker is None:
            return self._disabled("encoder")

        latest = self._encoder_worker.read_latest()
        if latest is not None:
            return latest
        return {"status": "error", "error": "waiting for first sample"}

    def _disabled(self, name: str) -> dict:
        return {
            "status": "disabled",
            "error": None,
        }

    def _error(self, name: str) -> dict:
        return {
            "status": "error",
            "error": self._errors.get(name, "unknown error"),
        }
