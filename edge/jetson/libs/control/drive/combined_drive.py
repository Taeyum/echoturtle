from dataclasses import dataclass, field

from jetson.libs.control.drive.dc_motor_drive import DCMotorDriveController
from jetson.libs.control.drive.servo_drive import ServoDriveConfig, ServoDriveController
from jetson.libs.control.drivers.mdd10a import MDD10AConfig


@dataclass(frozen=True)
class CombinedDriveConfig:
    motor: MDD10AConfig = field(default_factory=MDD10AConfig)
    servos: ServoDriveConfig = field(default_factory=ServoDriveConfig)


class CombinedDriveController:
    def __init__(
        self,
        config: CombinedDriveConfig | None = None,
        motor_controller: DCMotorDriveController | None = None,
        servo_controller: ServoDriveController | None = None,
    ):
        self.config = config or CombinedDriveConfig()
        self.motor_controller = motor_controller or DCMotorDriveController(config=self.config.motor)
        self.servo_controller = servo_controller or ServoDriveController(config=self.config.servos)

    def setup(self):
        self.motor_controller.setup()
        self.servo_controller.setup()

    def set_motor_speeds(self, left_speed: float, right_speed: float):
        self.motor_controller.set_motor_speeds(left_speed, right_speed)

    def set_left_speed(self, speed: float):
        self.motor_controller.set_left_speed(speed)

    def set_right_speed(self, speed: float):
        self.motor_controller.set_right_speed(speed)

    def stop_motors(self):
        self.motor_controller.stop()

    def set_servo_angle(self, name: str, angle: float):
        self.servo_controller.set_angle(name, angle)

    def set_servo_angles(self, angles: dict[str, float]):
        self.servo_controller.set_angles(angles)

    def home_servos(self):
        self.servo_controller.move_all_home()

    def disable_servo(self, name: str):
        self.servo_controller.disable(name)

    def disable_all_servos(self):
        self.servo_controller.disable_all()

    def stop(self):
        self.stop_motors()

    def cleanup(self):
        try:
            self.disable_all_servos()
        finally:
            try:
                self.servo_controller.cleanup()
            finally:
                self.motor_controller.cleanup()

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()
