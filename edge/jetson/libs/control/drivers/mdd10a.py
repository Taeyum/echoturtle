from dataclasses import dataclass

import Jetson.GPIO as GPIO
from Jetson.GPIO import gpio_pin_data


DEFAULT_PWM_FREQUENCY = 1000


@dataclass(frozen=True)
class MotorChannelConfig:
    pwm_pin: int
    dir_pin: int
    forward_high: bool = True


@dataclass(frozen=True)
class MDD10AConfig:
    left: MotorChannelConfig = MotorChannelConfig(pwm_pin=32, dir_pin=31, forward_high=True)
    right: MotorChannelConfig = MotorChannelConfig(pwm_pin=33, dir_pin=29, forward_high=True)
    pwm_frequency: int = DEFAULT_PWM_FREQUENCY


class MDD10AController:
    def __init__(self, config: MDD10AConfig | None = None):
        self.config = config or MDD10AConfig()
        self._initialized = False
        self._pwms = {}
        self._runtime_left = self.config.left
        self._runtime_right = self.config.right

    def setup(self):
        if self._initialized:
            return

        GPIO.setwarnings(False)
        current_mode = GPIO.getmode()
        if current_mode is None:
            GPIO.setmode(GPIO.BOARD)
            self._runtime_left = self.config.left
            self._runtime_right = self.config.right
        elif current_mode == GPIO.TEGRA_SOC:
            self._runtime_left = self._to_tegra_channel(self.config.left)
            self._runtime_right = self._to_tegra_channel(self.config.right)
        elif current_mode != GPIO.BOARD:
            raise RuntimeError(
                "MDD10AController requires Jetson.GPIO BOARD or TEGRA_SOC mode, "
                f"but the current mode is {current_mode!r}."
            )
        self._setup_channel("left", self.config.left)
        self._setup_channel("right", self.config.right)
        self._initialized = True

    def _setup_channel(self, name: str, channel: MotorChannelConfig):
        runtime_channel = self._runtime_channel(name)
        GPIO.setup(runtime_channel.pwm_pin, GPIO.OUT)
        GPIO.setup(runtime_channel.dir_pin, GPIO.OUT)

        pwm = GPIO.PWM(runtime_channel.pwm_pin, self.config.pwm_frequency)
        pwm.start(0)
        self._pwms[name] = pwm
        self._write_channel(runtime_channel, pwm, 0.0)

    def _write_channel(self, channel: MotorChannelConfig, pwm, speed: float):
        clamped = max(-1.0, min(1.0, float(speed)))
        forward = clamped >= 0.0
        dir_level = GPIO.HIGH if (forward == channel.forward_high) else GPIO.LOW
        duty_cycle = abs(clamped) * 100.0

        GPIO.output(channel.dir_pin, dir_level)
        pwm.ChangeDutyCycle(duty_cycle)

    def set_motor_speeds(self, left_speed: float, right_speed: float):
        self.setup()
        self._write_channel(self._runtime_left, self._pwms["left"], left_speed)
        self._write_channel(self._runtime_right, self._pwms["right"], right_speed)

    def stop(self):
        if not self._initialized:
            return
        self.set_motor_speeds(0.0, 0.0)

    def cleanup(self):
        if not self._initialized:
            return

        try:
            self.stop()
        finally:
            for pwm in self._pwms.values():
                try:
                    pwm.stop()
                except Exception:
                    pass
            self._pwms.clear()
            try:
                GPIO.cleanup()
            except Exception:
                pass
            self._initialized = False

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()

    def _runtime_channel(self, name: str) -> MotorChannelConfig:
        return self._runtime_left if name == "left" else self._runtime_right

    def _to_tegra_channel(self, channel: MotorChannelConfig) -> MotorChannelConfig:
        return MotorChannelConfig(
            pwm_pin=self._board_pin_to_tegra(channel.pwm_pin),
            dir_pin=self._board_pin_to_tegra(channel.dir_pin),
            forward_high=channel.forward_high,
        )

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
