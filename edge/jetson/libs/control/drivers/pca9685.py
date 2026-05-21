from dataclasses import dataclass

from board import SCL, SDA
import busio
from adafruit_pca9685 import PCA9685


@dataclass(frozen=True)
class PCA9685Config:
    address: int = 0x40
    frequency: int = 50


class PCA9685Driver:
    def __init__(self, config: PCA9685Config | None = None):
        self.config = config or PCA9685Config()
        self._i2c = None
        self._pca = None

    def setup(self):
        if self._pca is not None:
            return

        self._i2c = busio.I2C(SCL, SDA)
        self._pca = PCA9685(self._i2c, address=self.config.address)
        self._pca.frequency = self.config.frequency

    def set_channel_duty_cycle(self, channel: int, duty_cycle: int):
        self.setup()
        if channel < 0 or channel > 15:
            raise ValueError(f"Invalid PCA9685 channel: {channel}")

        clamped = max(0, min(0xFFFF, int(duty_cycle)))
        self._pca.channels[channel].duty_cycle = clamped

    def disable_channel(self, channel: int):
        self.set_channel_duty_cycle(channel, 0)

    def disable_all(self):
        self.setup()
        for channel in range(16):
            self._pca.channels[channel].duty_cycle = 0

    def cleanup(self):
        if self._pca is None:
            return

        try:
            self.disable_all()
        finally:
            try:
                self._pca.deinit()
            except Exception:
                pass
            self._pca = None
            self._i2c = None

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()

