"""Relay service layer that wraps RelayDriver with capability checks."""

from __future__ import annotations

from dataclasses import dataclass

from jetson.libs.config import RobotConfig
from jetson.libs.control import RelayConfig, RelayDriver


@dataclass(frozen=True)
class RelayState:
    status: str
    enabled: bool
    is_on: bool
    error: str | None = None


class RelayService:
    def __init__(self, *, enabled: bool, driver: RelayDriver | None = None):
        self.enabled = enabled
        self.driver = driver
        self._is_on = False
        self._initialized = False

    @classmethod
    def from_robot_config(cls, robot_config: RobotConfig) -> "RelayService":
        relay_cfg = robot_config.relay
        enabled = robot_config.has_capability("relay") and bool(relay_cfg.get("enabled", True))
        if not enabled:
            return cls(enabled=False, driver=None)
        return cls(enabled=True, driver=RelayDriver(RelayConfig()))

    def setup(self) -> None:
        if not self.enabled or self.driver is None:
            return
        if self._initialized:
            return
        self.driver.setup()
        self._initialized = True

    def on(self) -> RelayState:
        if not self.enabled or self.driver is None:
            return RelayState(status="disabled", enabled=False, is_on=False, error=None)
        try:
            self.setup()
            self.driver.on()
            self._is_on = True
            return RelayState(status="ok", enabled=True, is_on=True)
        except Exception as exc:
            return RelayState(status="error", enabled=True, is_on=self._is_on, error=f"{type(exc).__name__}: {exc}")

    def off(self) -> RelayState:
        if not self.enabled or self.driver is None:
            return RelayState(status="disabled", enabled=False, is_on=False, error=None)
        try:
            self.setup()
            self.driver.off()
            self._is_on = False
            return RelayState(status="ok", enabled=True, is_on=False)
        except Exception as exc:
            return RelayState(status="error", enabled=True, is_on=self._is_on, error=f"{type(exc).__name__}: {exc}")

    def toggle(self) -> RelayState:
        return self.off() if self._is_on else self.on()

    def state(self) -> RelayState:
        if not self.enabled or self.driver is None:
            return RelayState(status="disabled", enabled=False, is_on=False, error=None)
        return RelayState(status="ok", enabled=True, is_on=self._is_on, error=None)

    def cleanup(self) -> None:
        if self.driver is None:
            return
        try:
            self.driver.cleanup()
        finally:
            self._is_on = False
            self._initialized = False
