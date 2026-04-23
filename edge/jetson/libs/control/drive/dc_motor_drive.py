from jetson.libs.control.drivers.mdd10a import MDD10AConfig, MDD10AController


class DCMotorDriveController:
    def __init__(
        self,
        motor_driver: MDD10AController | None = None,
        config: MDD10AConfig | None = None,
    ):
        self.motor_driver = motor_driver or MDD10AController(config=config)
        self._left_speed = 0.0
        self._right_speed = 0.0

    def setup(self):
        self.motor_driver.setup()

    def set_left_speed(self, speed: float):
        self._left_speed = self._clamp_speed(speed)
        self.motor_driver.set_motor_speeds(self._left_speed, self._right_speed)

    def set_right_speed(self, speed: float):
        self._right_speed = self._clamp_speed(speed)
        self.motor_driver.set_motor_speeds(self._left_speed, self._right_speed)

    def set_motor_speeds(self, left_speed: float, right_speed: float):
        self._left_speed = self._clamp_speed(left_speed)
        self._right_speed = self._clamp_speed(right_speed)
        self.motor_driver.set_motor_speeds(self._left_speed, self._right_speed)

    def stop(self):
        self._left_speed = 0.0
        self._right_speed = 0.0
        self.motor_driver.stop()

    def cleanup(self):
        self.stop()
        self.motor_driver.cleanup()

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()

    @property
    def left_speed(self) -> float:
        return self._left_speed

    @property
    def right_speed(self) -> float:
        return self._right_speed

    def _clamp_speed(self, speed: float) -> float:
        return max(-1.0, min(1.0, float(speed)))
