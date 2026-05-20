"""Bridge /confirmed_trash ROS detections to MQTT trash_detected events."""

from __future__ import annotations

import os
import sys
from dataclasses import dataclass
from typing import Optional

import rclpy
from rclpy.node import Node
from vision_msgs.msg import Detection3D, Detection3DArray

from trashbot_mqtt_bridge.mqtt_client import EchoTurtleMqttClient, MqttSettings
from trashbot_mqtt_bridge.mqtt_messages import trash_detected_payload
from trashbot_mqtt_bridge.mqtt_topics import RobotTopics


INPUT_TOPIC = "/confirmed_trash"
DEFAULT_ROBOT_ID = "turtle_small_001"
DEFAULT_ROBOT_NAME = "작은 거북이"
DEFAULT_PLOGGING_ID = "plogging_dev_001"


@dataclass(frozen=True)
class ConfirmedTrash:
    trash_type: str
    trash_id: str
    confidence: float
    x: float
    y: float
    z: float

    @property
    def position(self) -> dict[str, float]:
        return {"x": self.x, "y": self.y, "z": self.z}


def parse_confirmed_detection(det: Detection3D) -> Optional[ConfirmedTrash]:
    """Parse aggregator output.

    trash_aggregator currently stores confirmed identity in the first
    hypothesis class_id as "TRASH_TYPE:trash_id".
    """

    if not det.results:
        return None

    hyp = det.results[0].hypothesis
    if ":" not in hyp.class_id:
        return None

    trash_type, trash_id = hyp.class_id.split(":", 1)
    if not trash_type or not trash_id:
        return None

    pos = det.bbox.center.position
    return ConfirmedTrash(
        trash_type=trash_type,
        trash_id=trash_id,
        confidence=float(hyp.score),
        x=float(pos.x),
        y=float(pos.y),
        z=float(pos.z),
    )


class TrashEventBridge(Node):
    def __init__(self) -> None:
        super().__init__("trash_event_bridge")

        self.declare_parameter("robot_id", os.getenv("ROBOT_ID", DEFAULT_ROBOT_ID))
        self.declare_parameter("robot_name", os.getenv("ROBOT_NAME", DEFAULT_ROBOT_NAME))
        self.declare_parameter(
            "plogging_id", os.getenv("PLOGGING_ID", DEFAULT_PLOGGING_ID)
        )

        self.robot_id = self._string_param("robot_id")
        self.robot_name = self._string_param("robot_name")
        self.plogging_id = self._string_param("plogging_id")
        self.topics = RobotTopics(self.robot_id)
        self.published_trash_ids: set[str] = set()

        settings = MqttSettings.from_env(self.robot_id)
        self.mqtt = EchoTurtleMqttClient(settings)
        self.mqtt.connect()

        self.sub = self.create_subscription(
            Detection3DArray, INPUT_TOPIC, self._on_confirmed_trash, 10
        )

        self.get_logger().info(
            "trash_event_bridge 시작: "
            f"{INPUT_TOPIC} -> {self.topics.events} "
            f"(robot_id={self.robot_id}, plogging_id={self.plogging_id}, "
            f"mqtt={settings.host}:{settings.port}, tls={settings.use_tls})"
        )

    def _string_param(self, name: str) -> str:
        return self.get_parameter(name).get_parameter_value().string_value

    def _on_confirmed_trash(self, msg: Detection3DArray) -> None:
        for det in msg.detections:
            confirmed = parse_confirmed_detection(det)
            if confirmed is None:
                self.get_logger().warn(
                    "confirmed detection 파싱 실패: "
                    "hypothesis.class_id는 'TRASH_TYPE:trash_id' 형식이어야 함"
                )
                continue

            if confirmed.trash_id in self.published_trash_ids:
                self.get_logger().debug(
                    f"이미 publish한 trash_id 무시: {confirmed.trash_id}"
                )
                continue

            payload = trash_detected_payload(
                robot_id=self.robot_id,
                robot_name=self.robot_name,
                plogging_id=self.plogging_id,
                trash_id=confirmed.trash_id,
                trash_type=confirmed.trash_type,
                confidence=confirmed.confidence,
                position=confirmed.position,
            )
            mid = self.mqtt.publish_json(self.topics.events, payload)
            self.published_trash_ids.add(confirmed.trash_id)
            self.get_logger().info(
                f"trash_detected publish: message_id={payload['message_id']} "
                f"trash_id={confirmed.trash_id} "
                f"type={confirmed.trash_type} conf={confirmed.confidence:.3f} "
                f"mid={mid}"
            )

    def destroy_node(self) -> bool:
        try:
            self.mqtt.disconnect()
        finally:
            return super().destroy_node()


def main() -> int:
    rclpy.init()
    try:
        node = TrashEventBridge()
    except Exception as e:
        print(f"[trash_event_bridge] 시작 실패: {e}", file=sys.stderr)
        rclpy.try_shutdown()
        return 1

    try:
        rclpy.spin(node)
    except KeyboardInterrupt:
        pass
    finally:
        if "node" in locals():
            node.destroy_node()
        rclpy.try_shutdown()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
