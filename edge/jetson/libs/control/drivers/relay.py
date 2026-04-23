from dataclasses import dataclass

import Jetson.GPIO as GPIO

from jetson.configs.hardware.pins import HARDWARE_PINS


@dataclass(frozen=True)
class RelayConfig:
    pin: int = HARDWARE_PINS.relay.in_pin
    active_low: bool = HARDWARE_PINS.relay.active_low


class RelayDriver:
    def __init__(self, config: RelayConfig | None = None):
        self.config = config or RelayConfig()
        self._initialized = False
        self._is_on = False

    def setup(self):
        if self._initialized:
            return

        GPIO.setwarnings(False)
        current_mode = GPIO.getmode()
        if current_mode is None:
            GPIO.setmode(GPIO.BOARD)
        elif current_mode != GPIO.BOARD:
            raise RuntimeError(
                "RelayDriver requires Jetson.GPIO BOARD mode, "
                f"but the current mode is {current_mode!r}."
            )

        self._setup_pin()
        self._initialized = True
        self._write(False)

    def on(self):
        self.setup()
        self._write(True)

    def off(self):
        self.setup()
        self._write(False)

    def toggle(self):
        self.setup()
        self._write(not self._is_on)

    def cleanup(self):
        try:
            if self._initialized:
                try:
                    self._write(False)
                except Exception:
                    pass
        finally:
            try:
                GPIO.cleanup(self.config.pin)
            except Exception:
                pass
            self._initialized = False
            self._is_on = False

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()

    def _setup_pin(self):
        try:
            GPIO.setup(self.config.pin, GPIO.OUT, initial=self._off_level())
        except Exception:
            try:
                GPIO.cleanup(self.config.pin)
            except Exception:
                pass
            GPIO.setup(self.config.pin, GPIO.OUT, initial=self._off_level())

    def _write(self, enabled: bool):
        GPIO.output(self.config.pin, self._on_level() if enabled else self._off_level())
        self._is_on = enabled

    def _on_level(self):
        return GPIO.LOW if self.config.active_low else GPIO.HIGH

    def _off_level(self):
        return GPIO.HIGH if self.config.active_low else GPIO.LOW
