from dataclasses import dataclass, field

from jetson.libs.control.drivers.pca9685 import PCA9685Driver


@dataclass(frozen=True)
class ServoChannelConfig:
    channel: int
    min_duty_cycle: int = 2600
    max_duty_cycle: int = 7200
    min_angle: float = 0.0
    max_angle: float = 180.0
    home_angle: float = 90.0


@dataclass(frozen=True)
class ServoDriveConfig:
    servos: dict[str, ServoChannelConfig] = field(default_factory=dict)


class ServoDriveController:
    def __init__(
        self,
        driver: PCA9685Driver | None = None,
        config: ServoDriveConfig | None = None,
    ):
        self.driver = driver or PCA9685Driver()
        self.config = config or ServoDriveConfig()

    def setup(self):
        self.driver.setup()

    def set_angle(self, name: str, angle: float):
        servo = self._get_servo(name)
        clamped = max(servo.min_angle, min(servo.max_angle, float(angle)))
        span_angle = servo.max_angle - servo.min_angle
        if span_angle <= 0:
            raise ValueError(f"Invalid angle range for servo '{name}'")

        ratio = (clamped - servo.min_angle) / span_angle
        duty_cycle = servo.min_duty_cycle + ratio * (servo.max_duty_cycle - servo.min_duty_cycle)
        self.driver.set_channel_duty_cycle(servo.channel, int(duty_cycle))

    def set_angles(self, angles: dict[str, float]):
        for name, angle in angles.items():
            self.set_angle(name, angle)

    def move_all_home(self):
        for name, servo in self.config.servos.items():
            self.set_angle(name, servo.home_angle)

    def disable(self, name: str):
        servo = self._get_servo(name)
        self.driver.disable_channel(servo.channel)

    def disable_all(self):
        if self.config.servos:
            for servo in self.config.servos.values():
                self.driver.disable_channel(servo.channel)
            return
        self.driver.disable_all()

    def cleanup(self):
        self.driver.cleanup()

    def _get_servo(self, name: str) -> ServoChannelConfig:
        if name not in self.config.servos:
            raise KeyError(f"Unknown servo '{name}'")
        return self.config.servos[name]

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()
