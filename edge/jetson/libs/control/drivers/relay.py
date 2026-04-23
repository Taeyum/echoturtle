"""Single-channel relay driver for Jetson GPIO."""

from __future__ import annotations

from dataclasses import dataclass

import Jetson.GPIO as GPIO

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.control.drivers._gpio_runtime import cleanup_pins, ensure_board_mode, setup_output


@dataclass(frozen=True)
class RelayConfig:
    """Relay wiring and logic-level configuration."""

    pin: int = HARDWARE_PINS.relay.in_pin
    active_low: bool = HARDWARE_PINS.relay.active_low


class RelayDriver:
    """Control a relay module connected to a Jetson BOARD pin."""

    def __init__(self, config: RelayConfig | None = None):
        self.config = config or RelayConfig()
        self._initialized = False
        self._is_on = False

    def setup(self) -> None:
        if self._initialized:
            return

        ensure_board_mode("RelayDriver")
        setup_output(self.config.pin, initial=self._off_level())
        self._initialized = True
        self._write(False)

    def on(self) -> None:
        self.setup()
        self._write(True)

    def off(self) -> None:
        self.setup()
        self._write(False)

    def toggle(self) -> None:
        self.setup()
        self._write(not self._is_on)

    def cleanup(self) -> None:
        try:
            if self._initialized:
                try:
                    self._write(False)
                except Exception:
                    pass
        finally:
            cleanup_pins([self.config.pin])
            self._initialized = False
            self._is_on = False

    def __enter__(self) -> "RelayDriver":
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb) -> None:
        self.cleanup()

    def _write(self, enabled: bool) -> None:
        GPIO.output(self.config.pin, self._on_level() if enabled else self._off_level())
        self._is_on = enabled

    def _on_level(self) -> int:
        return GPIO.LOW if self.config.active_low else GPIO.HIGH

    def _off_level(self) -> int:
        return GPIO.HIGH if self.config.active_low else GPIO.LOW
