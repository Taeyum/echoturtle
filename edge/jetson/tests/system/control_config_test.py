from pathlib import Path

from jetson.libs.config import RobotConfig
from jetson.libs.services.control.commands import ControlCommand, MotorCommand, ServoCommand
from jetson.libs.services.control.drive_service import DriveControlService


class FakeController:
    def __init__(self):
        self.motor_speeds = None
        self.servo_angles = None

    def set_motor_speeds(self, left, right):
        self.motor_speeds = (left, right)

    def set_servo_angles(self, angles):
        self.servo_angles = angles

    def stop_motors(self):
        self.motor_speeds = (0.0, 0.0)

    def home_servos(self):
        self.servo_angles = {}


def robot_config(data):
    return RobotConfig(profile="test", path=Path("test.yaml"), data=data)


def test_drive_service_applies_per_motor_limits_and_inversion():
    service = DriveControlService.from_robot_config(
        FakeController(),
        robot_config(
            {
                "control": {
                    "motors": {
                        "left": {
                            "min": -0.4,
                            "max": 0.6,
                            "invert": True,
                        },
                        "right": {
                            "min": -0.3,
                            "max": 0.8,
                        },
                    }
                }
            }
        ),
    )

    assert service.motor_speeds_from_command(MotorCommand(left=0.9, right=-0.9)) == {
        "left": -0.4,
        "right": -0.3,
    }


def test_drive_service_applies_per_servo_inversion_and_name_override():
    service = DriveControlService.from_robot_config(
        FakeController(),
        robot_config(
            {
                "control": {
                    "servo": {
                        "invert_fields": [],
                        "fields": {
                            "head_x": {
                                "servo_name": "neck_pan",
                                "invert": True,
                            },
                            "front_left_y": {
                                "invert": False,
                            },
                        },
                    }
                }
            }
        ),
    )

    angles = service.servo_angles_from_command(
        ServoCommand(head_x=1.0, front_left_y=1.0)
    )

    assert angles["neck_pan"] == 0.0
    assert angles["front_left_y"] == 180.0


def test_drive_service_keeps_legacy_front_left_y_inversion_by_default():
    service = DriveControlService.from_robot_config(
        FakeController(),
        robot_config({"control": {"servo": {}}}),
    )

    angles = service.servo_angles_from_command(ServoCommand(front_left_y=1.0))

    assert angles["front_left_y"] == 0.0


def test_drive_service_reports_last_applied_actuator_status():
    service = DriveControlService.from_robot_config(
        FakeController(),
        robot_config(
            {
                "control": {
                    "motors": {
                        "left": {
                            "max": 0.5,
                        },
                    },
                    "servo": {
                        "invert_fields": [],
                        "fields": {
                            "head_x": {
                                "servo_name": "neck_pan",
                                "invert": True,
                            },
                        },
                    },
                }
            }
        ),
    )

    service.apply_command(
        ControlCommand(
            timestamp=1,
            motors=MotorCommand(left=0.9, right=-0.25),
            servos=ServoCommand(head_x=1.0),
        )
    )

    payload = service.status_payload()
    assert payload["motors"]["left"]["speed"] == 0.5
    assert payload["motors"]["right"]["speed"] == -0.25
    assert payload["servos"]["head_x"]["name"] == "neck_pan"
    assert payload["servos"]["head_x"]["angle_deg"] == 0.0
