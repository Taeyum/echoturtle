from dataclasses import dataclass
import threading

import Jetson.GPIO as GPIO
from Jetson.GPIO import gpio_pin_data

from jetson.configs.hardware.pins import HARDWARE_PINS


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
        invert_direction=False,
    )
    right: EncoderChannelConfig = EncoderChannelConfig(
        pin_a=HARDWARE_PINS.encoder.right_a_pin,
        pin_b=HARDWARE_PINS.encoder.right_b_pin,
        invert_direction=False,
    )


class _QuadratureEncoder:
    def __init__(self, config: EncoderChannelConfig):
        self.config = config
        self.runtime_pin_a = self._board_pin_to_tegra(config.pin_a)
        self.runtime_pin_b = self._board_pin_to_tegra(config.pin_b)
        self._count = 0
        self._last_state = 0
        self._lock = threading.Lock()

    def setup(self):
        GPIO.setup(self.runtime_pin_a, GPIO.IN)
        GPIO.setup(self.runtime_pin_b, GPIO.IN)
        self._last_state = self._read_state()
        GPIO.add_event_detect(self.runtime_pin_a, GPIO.BOTH, callback=self._handle_edge)
        GPIO.add_event_detect(self.runtime_pin_b, GPIO.BOTH, callback=self._handle_edge)

    def cleanup(self):
        for pin in (self.runtime_pin_a, self.runtime_pin_b):
            try:
                GPIO.remove_event_detect(pin)
            except Exception:
                pass

    def get_count(self) -> int:
        with self._lock:
            return self._count

    def reset(self):
        with self._lock:
            self._count = 0
            self._last_state = self._read_state()

    def _handle_edge(self, _channel):
        with self._lock:
            current_state = self._read_state()
            if current_state == self._last_state:
                return
            delta = _QUADRATURE_TRANSITIONS.get((self._last_state, current_state), 0)
            if self.config.invert_direction:
                delta *= -1
            self._count += delta
            self._last_state = current_state

    def _read_state(self) -> int:
        a = 1 if GPIO.input(self.runtime_pin_a) else 0
        b = 1 if GPIO.input(self.runtime_pin_b) else 0
        return (a << 1) | b

    def _board_pin_to_tegra(self, board_pin: int) -> str:
        _, _, channel_data = gpio_pin_data.get_data()
        board_info = channel_data["BOARD"].get(board_pin)
        if board_info is None:
            raise ValueError(f"Unknown BOARD pin: {board_pin}")
        for tegra_name, tegra_info in channel_data["TEGRA_SOC"].items():
            if (
                tegra_info.line_offset == board_info.line_offset
                and tegra_info.gpio_chip == board_info.gpio_chip
            ):
                return tegra_name
        raise ValueError(f"Unable to map BOARD pin {board_pin} to a TEGRA_SOC pin")


class DualMotorEncoderDriver:
    def __init__(self, config: DualEncoderConfig | None = None):
        self.config = config or DualEncoderConfig()
        self._initialized = False
        self.left = _QuadratureEncoder(self.config.left)
        self.right = _QuadratureEncoder(self.config.right)

    def setup(self):
        if self._initialized:
            return
        GPIO.setwarnings(False)
        current_mode = GPIO.getmode()
        if current_mode is None:
            GPIO.setmode(GPIO.TEGRA_SOC)
        elif current_mode != GPIO.TEGRA_SOC:
            raise RuntimeError(
                "DualMotorEncoderDriver requires Jetson.GPIO TEGRA_SOC mode, "
                f"but the current mode is {current_mode!r}."
            )
        self.left.setup()
        self.right.setup()
        self._initialized = True

    def get_counts(self) -> tuple[int, int]:
        self.setup()
        return self.left.get_count(), self.right.get_count()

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
            try:
                GPIO.cleanup(
                    [
                        self.left.runtime_pin_a,
                        self.left.runtime_pin_b,
                        self.right.runtime_pin_a,
                        self.right.runtime_pin_b,
                    ]
                )
            except Exception:
                pass
            self._initialized = False

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()
