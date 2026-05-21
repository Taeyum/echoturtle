"""Typed control commands shared by runtime transports."""

from __future__ import annotations

from dataclasses import dataclass


SERVO_FIELDS = (
    "head_x",
    "head_y",
    "front_left_x",
    "front_left_y",
    "front_right_x",
    "front_right_y",
    "rear_left_x",
    "rear_right_x",
)


@dataclass
class MotorCommand:
    left: float = 0.0
    right: float = 0.0

    def clamp(self):
        self.left = _clamp_normalized(self.left)
        self.right = _clamp_normalized(self.right)


@dataclass
class ServoCommand:
    head_x: float | None = None
    head_y: float | None = None
    front_left_x: float | None = None
    front_left_y: float | None = None
    front_right_x: float | None = None
    front_right_y: float | None = None
    rear_left_x: float | None = None
    rear_right_x: float | None = None

    def clamp(self):
        for attr in SERVO_FIELDS:
            value = getattr(self, attr)
            if value is not None:
                setattr(self, attr, _clamp_normalized(value))


@dataclass
class ControlCommand:
    timestamp: int
    motors: MotorCommand
    servos: ServoCommand
    seq: int | None = None

    @staticmethod
    def from_payload(data: dict) -> "ControlCommand | None":
        """Build a command from the current control message payload shape."""

        if data.get("type") != "control":
            return None

        drive_data = _section(data, "drive")
        motors = MotorCommand(
            left=drive_data.get("left", 0.0),
            right=drive_data.get("right", 0.0),
        )
        motors.clamp()

        head_data = _section(data, "head")
        front_left_data = _section(data, "front_left")
        front_right_data = _section(data, "front_right")
        rear_left_data = _section(data, "rear_left")
        rear_right_data = _section(data, "rear_right")

        servos = ServoCommand(
            head_x=head_data.get("x"),
            head_y=head_data.get("y"),
            front_left_x=front_left_data.get("x"),
            front_left_y=front_left_data.get("y"),
            front_right_x=front_right_data.get("x"),
            front_right_y=front_right_data.get("y"),
            # Backward compatibility: accept legacy rear y payloads if x is not present.
            rear_left_x=rear_left_data.get("x", rear_left_data.get("y")),
            rear_right_x=rear_right_data.get("x", rear_right_data.get("y")),
        )
        servos.clamp()

        return ControlCommand(
            timestamp=int(data.get("timestamp", 0)),
            motors=motors,
            servos=servos,
            seq=_optional_int(data.get("seq")),
        )


def _section(data: dict, name: str) -> dict:
    value = data.get(name, {})
    if not isinstance(value, dict):
        raise ValueError(f"Control payload section must be an object: {name}")
    return value


def _clamp_normalized(value: float) -> float:
    return max(-1.0, min(1.0, float(value)))


def _optional_int(value) -> int | None:
    if value is None:
        return None
    return int(value)
