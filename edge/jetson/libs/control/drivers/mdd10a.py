from dataclasses import dataclass

import Jetson.GPIO as GPIO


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

    def setup(self):
        if self._initialized:
            return

        GPIO.setwarnings(False)
        GPIO.setmode(GPIO.BOARD)
        self._setup_channel("left", self.config.left)
        self._setup_channel("right", self.config.right)
        self._initialized = True

    def _setup_channel(self, name: str, channel: MotorChannelConfig):
        GPIO.setup(channel.pwm_pin, GPIO.OUT)
        GPIO.setup(channel.dir_pin, GPIO.OUT)

        pwm = GPIO.PWM(channel.pwm_pin, self.config.pwm_frequency)
        pwm.start(0)
        self._pwms[name] = pwm
        self._write_channel(channel, pwm, 0.0)

    def _write_channel(self, channel: MotorChannelConfig, pwm, speed: float):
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

