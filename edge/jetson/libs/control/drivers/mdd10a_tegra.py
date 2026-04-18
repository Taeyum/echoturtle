from dataclasses import dataclass

import Jetson.GPIO as GPIO


DEFAULT_PWM_FREQUENCY = 1000


@dataclass(frozen=True)
class TegraMotorChannelConfig:
    pwm_pin: str
    dir_pin: str
    forward_high: bool = True


@dataclass(frozen=True)
class MDD10ATegraConfig:
    left: TegraMotorChannelConfig
    right: TegraMotorChannelConfig
    pwm_frequency: int = DEFAULT_PWM_FREQUENCY


class MDD10ATegraController:
    def __init__(self, config: MDD10ATegraConfig):
        self.config = config
        self._initialized = False
        self._pwms = {}

    def setup(self):
        if self._initialized:
            return

        GPIO.setwarnings(False)
        current_mode = GPIO.getmode()
        if current_mode is None:
            GPIO.setmode(GPIO.TEGRA_SOC)
        elif current_mode != GPIO.TEGRA_SOC:
            raise RuntimeError(
                "MDD10ATegraController requires Jetson.GPIO TEGRA_SOC mode, "
                f"but the current mode is {current_mode!r}."
            )

        self._setup_channel("left", self.config.left)
        self._setup_channel("right", self.config.right)
        self._initialized = True

    def _setup_channel(self, name: str, channel: TegraMotorChannelConfig):
        GPIO.setup(channel.pwm_pin, GPIO.OUT)
        GPIO.setup(channel.dir_pin, GPIO.OUT)

        pwm = GPIO.PWM(channel.pwm_pin, self.config.pwm_frequency)
        pwm.start(0)
        self._pwms[name] = pwm
        self._write_channel(channel, pwm, 0.0)

    def _write_channel(self, channel: TegraMotorChannelConfig, pwm, speed: float):
        clamped = max(-1.0, min(1.0, float(speed)))
        forward = clamped >= 0.0
        dir_level = GPIO.HIGH if (forward == channel.forward_high) else GPIO.LOW
        duty_cycle = abs(clamped) * 100.0

        GPIO.output(channel.dir_pin, dir_level)
        pwm.ChangeDutyCycle(duty_cycle)

    def set_motor_speeds(self, left_speed: float, right_speed: float):
        self.setup()
        self._write_channel(self.config.left, self._pwms["left"], left_speed)
        self._write_channel(self.config.right, self._pwms["right"], right_speed)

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
