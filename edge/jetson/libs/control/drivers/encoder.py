from dataclasses import dataclass
import threading

import Jetson.GPIO as GPIO

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.control.drivers._gpio_runtime import cleanup_pins, ensure_board_mode, remove_event_detect, setup_input


_QUADRATURE_TRANSITIONS = {
    (0b00, 0b01): 1,
    (0b01, 0b11): 1,
    (0b11, 0b10): 1,
    (0b10, 0b00): 1,
    (0b00, 0b10): -1,
    (0b10, 0b11): -1,
    (0b11, 0b01): -1,
    (0b01, 0b00): -1,
}


@dataclass(frozen=True)
class EncoderChannelConfig:
    pin_a: int
    pin_b: int
    invert_direction: bool = False


@dataclass(frozen=True)
class DualEncoderConfig:
    left: EncoderChannelConfig = EncoderChannelConfig(
        pin_a=HARDWARE_PINS.encoder.left_a_pin,
        pin_b=HARDWARE_PINS.encoder.left_b_pin,
        invert_direction=HARDWARE_PINS.encoder.left_invert_direction,
    )
    right: EncoderChannelConfig = EncoderChannelConfig(
        pin_a=HARDWARE_PINS.encoder.right_a_pin,
        pin_b=HARDWARE_PINS.encoder.right_b_pin,
        invert_direction=HARDWARE_PINS.encoder.right_invert_direction,
    )


class _QuadratureEncoder:
    def __init__(self, config: EncoderChannelConfig):
        self.config = config
        self.runtime_pin_a = config.pin_a
        self.runtime_pin_b = config.pin_b
        self._count = 0
        self._last_state = 0
        self._invalid_transitions = 0
        self._lock = threading.Lock()

    def setup(self):
        setup_input(self.runtime_pin_a)
        setup_input(self.runtime_pin_b)
        self._last_state = self._read_state()
        GPIO.add_event_detect(self.runtime_pin_a, GPIO.BOTH, callback=self._handle_edge)
        GPIO.add_event_detect(self.runtime_pin_b, GPIO.BOTH, callback=self._handle_edge)

    def cleanup(self):
        for pin in (self.runtime_pin_a, self.runtime_pin_b):
            remove_event_detect(pin)

    def get_count(self) -> int:
        with self._lock:
            return self._count

    def get_state(self) -> int:
        return self._read_state()

    def get_snapshot(self) -> tuple[int, int, int]:
        with self._lock:
            return self._count, self._read_state(), self._invalid_transitions

    def poll(self):
        with self._lock:
            self._apply_state(self._read_state())

    def reset(self):
        with self._lock:
            self._count = 0
            self._invalid_transitions = 0
            self._last_state = self._read_state()

    def _handle_edge(self, _channel):
        with self._lock:
            self._apply_state(self._read_state())

    def _apply_state(self, current_state: int):
        if current_state == self._last_state:
            return
        delta = _QUADRATURE_TRANSITIONS.get((self._last_state, current_state))
        if delta is None:
            self._invalid_transitions += 1
            self._last_state = current_state
            return
        if self.config.invert_direction:
            delta *= -1
        self._count += delta
        self._last_state = current_state

    def _read_state(self) -> int:
        a = 1 if GPIO.input(self.runtime_pin_a) else 0
        b = 1 if GPIO.input(self.runtime_pin_b) else 0
        return (a << 1) | b

class DualMotorEncoderDriver:
    def __init__(self, config: DualEncoderConfig | None = None):
        self.config = config or DualEncoderConfig()
        self._initialized = False
        self.left = _QuadratureEncoder(self.config.left)
        self.right = _QuadratureEncoder(self.config.right)

    def setup(self):
        if self._initialized:
            return
        ensure_board_mode("DualMotorEncoderDriver")
        self.left.setup()
        self.right.setup()
        self._initialized = True

    def get_counts(self) -> tuple[int, int]:
        self.setup()
        return self.left.get_count(), self.right.get_count()

    def get_snapshots(self) -> tuple[tuple[int, int, int], tuple[int, int, int]]:
        self.setup()
        return self.left.get_snapshot(), self.right.get_snapshot()

    def poll(self):
        self.setup()
        self.left.poll()
        self.right.poll()

    def reset(self):
        self.setup()
        self.left.reset()
        self.right.reset()

    def cleanup(self):
        if not self._initialized:
            return
        try:
            self.left.cleanup()
            self.right.cleanup()
        finally:
            cleanup_pins(
                [
                    self.left.runtime_pin_a,
                    self.left.runtime_pin_b,
                    self.right.runtime_pin_a,
                    self.right.runtime_pin_b,
                ]
            )
            self._initialized = False

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()
