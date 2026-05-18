"""MQTT topic helpers for the Eco Turtle backend contract."""

from dataclasses import dataclass


ROOT_TOPIC = "eco-turtle"


@dataclass(frozen=True)
class RobotTopics:
    """Build robot-scoped MQTT topics from a robot id."""

    robot_id: str

    @property
    def status(self) -> str:
        return f"{ROOT_TOPIC}/robots/{self.robot_id}/status"

    @property
    def events(self) -> str:
        return f"{ROOT_TOPIC}/robots/{self.robot_id}/events"

    @property
    def errors(self) -> str:
        return f"{ROOT_TOPIC}/robots/{self.robot_id}/errors"

    @property
    def commands(self) -> str:
        return f"{ROOT_TOPIC}/robots/{self.robot_id}/commands"

    @property
    def manual_control(self) -> str:
        return f"{ROOT_TOPIC}/robots/{self.robot_id}/manual-control"


@dataclass(frozen=True)
class BinTopics:
    """Build bin-scoped MQTT topics from a bin id."""

    bin_id: str

    @property
    def status(self) -> str:
        return f"{ROOT_TOPIC}/bins/{self.bin_id}/status"

    @property
    def events(self) -> str:
        return f"{ROOT_TOPIC}/bins/{self.bin_id}/events"
