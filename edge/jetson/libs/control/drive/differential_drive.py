from jetson.libs.control.drivers.mdd10a import MDD10AController


class DifferentialDriveController:
    def __init__(self, motor_driver: MDD10AController | None = None):
        self.motor_driver = motor_driver or MDD10AController()

    def setup(self):
        self.motor_driver.setup()

    def set_wheel_speeds(self, left_speed: float, right_speed: float):
        self.motor_driver.set_motor_speeds(left_speed, right_speed)

    def drive(self, linear: float, angular: float):
        left_speed = max(-1.0, min(1.0, linear - angular))
        right_speed = max(-1.0, min(1.0, linear + angular))
        self.set_wheel_speeds(left_speed, right_speed)

    def forward(self, speed: float):
        speed = abs(speed)
        self.set_wheel_speeds(speed, speed)

    def backward(self, speed: float):
        speed = abs(speed)
        self.set_wheel_speeds(-speed, -speed)

    def turn_left(self, speed: float):
        speed = abs(speed)
        self.set_wheel_speeds(-speed, speed)

    def turn_right(self, speed: float):
        speed = abs(speed)
        self.set_wheel_speeds(speed, -speed)

    def stop(self):
        self.motor_driver.stop()

    def cleanup(self):
        self.motor_driver.cleanup()

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()

