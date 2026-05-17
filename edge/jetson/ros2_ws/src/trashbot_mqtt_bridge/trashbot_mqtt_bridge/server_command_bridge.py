"""Bridge backend MQTT command messages to a ROS2 command topic."""

from __future__ import annotations

import json
import os
import sys
from dataclasses import dataclass
from typing import Any, Optional

import rclpy
from rclpy.node import Node
from std_msgs.msg import String

from trashbot_mqtt_bridge.mqtt_client import EchoTurtleMqttClient, MqttSettings
from trashbot_mqtt_bridge.mqtt_topics import RobotTopics


DEFAULT_ROBOT_ID = "turtle_small_001"
DEFAULT_COMMAND_TOPIC = "/commands"


@dataclass(frozen=True)
class ServerCommand:
    message_id: str
    command_id: str
    action: str
    raw: dict[str, Any]

    @property
    def ros_payload(self) -> str:
        return json.dumps(self.raw, ensure_ascii=False, separators=(",", ":"))


def parse_command_payload(payload: str) -> Optional[ServerCommand]:
    try:
        message = json.loads(payload)
    except json.JSONDecodeError:
        return None

    if not isinstance(message, dict):
        return None

    if message.get("type") != "command":
        return None

    command_id = message.get("command_id")
    data = message.get("data")
    if not isinstance(command_id, str) or not command_id:
        return None
    if not isinstance(data, dict):
        return None

    action = data.get("action")
    if not isinstance(action, str) or not action:
        return None

    message_id = message.get("message_id", "")
    if not isinstance(message_id, str):
        message_id = ""

    return ServerCommand(
        message_id=message_id,
        command_id=command_id,
        action=action,
        raw=message,
    )


class ServerCommandBridge(Node):
    def __init__(self) -> None:
        super().__init__("server_command_bridge")

        self.declare_parameter("robot_id", os.getenv("ROBOT_ID", DEFAULT_ROBOT_ID))
        self.declare_parameter(
            "command_topic", os.getenv("ROS_COMMAND_TOPIC", DEFAULT_COMMAND_TOPIC)
        )

        self.robot_id = self._string_param("robot_id")
        self.command_topic = self._string_param("command_topic")
        self.topics = RobotTopics(self.robot_id)

        self.command_pub = self.create_publisher(String, self.command_topic, 10)

        settings = MqttSettings.from_env(self.robot_id)
        self.mqtt = EchoTurtleMqttClient(settings)
        self.mqtt.set_message_callback(self._on_mqtt_message)
        self.mqtt.connect()
        self.mqtt.subscribe(self.topics.commands)

        self.get_logger().info(
            "server_command_bridge 시작: "
            f"{self.topics.commands} -> {self.command_topic} "
            f"(robot_id={self.robot_id}, mqtt={settings.host}:{settings.port}, "
            f"tls={settings.use_tls})"
        )

    def _string_param(self, name: str) -> str:
        return str(self.get_parameter(name).value)

    def _on_mqtt_message(self, _client, _userdata, msg) -> None:
        payload = msg.payload.decode("utf-8", errors="replace")
        command = parse_command_payload(payload)
        if command is None:
            self.get_logger().warn(
                f"server command 무시: 유효한 command payload가 아님 topic={msg.topic}"
            )
            return

        ros_msg = String()
        ros_msg.data = command.ros_payload
        self.command_pub.publish(ros_msg)

        self.get_logger().info(
            "server command 수신: "
            f"message_id={command.message_id or '-'} "
            f"command_id={command.command_id} action={command.action} "
            f"-> {self.command_topic}"
        )

    def destroy_node(self) -> bool:
        try:
            self.mqtt.disconnect()
        finally:
            return super().destroy_node()


def main() -> int:
    rclpy.init()
    try:
        node = ServerCommandBridge()
    except Exception as e:
        print(f"[server_command_bridge] 시작 실패: {e}", file=sys.stderr)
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
