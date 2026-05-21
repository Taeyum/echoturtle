from dataclasses import dataclass

import Jetson.GPIO as GPIO
from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.control.drivers._gpio_runtime import cleanup_pins, ensure_board_mode, setup_output


DEFAULT_PWM_FREQUENCY = 1000


@dataclass(frozen=True)
class MotorChannelConfig:
    pwm_pin: int
    dir_pin: int
    forward_high: bool = True


@dataclass(frozen=True)
class MDD10AConfig:
    left: MotorChannelConfig = MotorChannelConfig(
        pwm_pin=HARDWARE_PINS.mdd10a.left_pwm_pin,
        dir_pin=HARDWARE_PINS.mdd10a.left_dir_pin,
        forward_high=HARDWARE_PINS.mdd10a.left_forward_high,
    )
    right: MotorChannelConfig = MotorChannelConfig(
        pwm_pin=HARDWARE_PINS.mdd10a.right_pwm_pin,
        dir_pin=HARDWARE_PINS.mdd10a.right_dir_pin,
        forward_high=HARDWARE_PINS.mdd10a.right_forward_high,
    )
    pwm_frequency: int = DEFAULT_PWM_FREQUENCY


class MDD10AController:
    def __init__(self, config: MDD10AConfig | None = None):
        self.config = config or MDD10AConfig()
        self._initialized = False
        self._pwms = {}
        self._left = self.config.left
        self._right = self.config.right

    def setup(self):
        if self._initialized:
            return

        ensure_board_mode("MDD10AController")
        self._setup_channel("left")
        self._setup_channel("right")
        self._initialized = True

    def _setup_channel(self, name: str):
        channel = self._channel(name)
        setup_output(channel.pwm_pin, initial=GPIO.LOW)
        setup_output(channel.dir_pin, initial=GPIO.LOW)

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
        self._write_channel(self._left, self._pwms["left"], left_speed)
        self._write_channel(self._right, self._pwms["right"], right_speed)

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
            cleanup_pins(
                [
                    self._left.pwm_pin,
                    self._left.dir_pin,
                    self._right.pwm_pin,
                    self._right.dir_pin,
                ]
            )
            self._initialized = False

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()

    def _channel(self, name: str) -> MotorChannelConfig:
        return self._left if name == "left" else self._right
