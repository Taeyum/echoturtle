"""Publish robot heartbeat and status snapshots to MQTT."""

from __future__ import annotations

import os
import sys

import rclpy
from rclpy.node import Node

from trashbot_mqtt_bridge.mqtt_client import EchoTurtleMqttClient, MqttSettings
from trashbot_mqtt_bridge.mqtt_messages import (
    heartbeat_payload,
    robot_status_payload,
)
from trashbot_mqtt_bridge.mqtt_topics import RobotTopics


DEFAULT_ROBOT_ID = "turtle_small_001"
DEFAULT_ROBOT_NAME = "작은 거북이"
DEFAULT_PLOGGING_ID = "plogging_dev_001"
DEFAULT_INITIAL_STATE = "IDLE"
DEFAULT_HEARTBEAT_INTERVAL_SEC = 1.0
DEFAULT_STATUS_INTERVAL_SEC = 5.0

ROBOT_STATES = {
    "INITIALIZING",
    "IDLE",
    "PATROLLING",
    "MANUAL_CONTROL",
    "RETURNING_TO_POINT",
    "RETURNING_TO_START",
    "PUSH_APPROACHING",
    "PUSH_EXECUTING",
    "PUSH_VERIFYING",
    "SUCTION_APPROACHING",
    "SUCTION_EXECUTING",
    "SUCTION_VERIFYING",
    "EXPRESSING",
    "ENDED",
    "ERROR",
    "EMERGENCY_STOPPED",
}


class RobotStatusPublisher(Node):
    def __init__(self) -> None:
        super().__init__("robot_status_publisher")

        self.declare_parameter("robot_id", os.getenv("ROBOT_ID", DEFAULT_ROBOT_ID))
        self.declare_parameter("robot_name", os.getenv("ROBOT_NAME", DEFAULT_ROBOT_NAME))
        self.declare_parameter(
            "plogging_id", os.getenv("PLOGGING_ID", DEFAULT_PLOGGING_ID)
        )
        self.declare_parameter(
            "initial_state",
            os.getenv("ROBOT_INITIAL_STATE", DEFAULT_INITIAL_STATE),
        )
        self.declare_parameter(
            "heartbeat_interval_sec",
            float(os.getenv("HEARTBEAT_INTERVAL_SEC", DEFAULT_HEARTBEAT_INTERVAL_SEC)),
        )
        self.declare_parameter(
            "status_interval_sec",
            float(os.getenv("ROBOT_STATUS_INTERVAL_SEC", DEFAULT_STATUS_INTERVAL_SEC)),
        )

        self.robot_id = self._string_param("robot_id")
        self.robot_name = self._string_param("robot_name")
        self.plogging_id = self._string_param("plogging_id")
        self.state = self._normalize_state(self._string_param("initial_state"))
        self.heartbeat_interval_sec = self._float_param("heartbeat_interval_sec")
        self.status_interval_sec = self._float_param("status_interval_sec")

        self.topics = RobotTopics(self.robot_id)
        settings = MqttSettings.from_env(self.robot_id)
        self.mqtt = EchoTurtleMqttClient(settings)
        self.mqtt.connect()

        self.heartbeat_timer = self.create_timer(
            self.heartbeat_interval_sec,
            self._publish_heartbeat,
        )
        self.status_timer = self.create_timer(
            self.status_interval_sec,
            self._publish_robot_status,
        )

        self._publish_heartbeat()
        self._publish_robot_status()

        self.get_logger().info(
            "robot_status_publisher 시작: "
            f"{self.topics.status} "
            f"(state={self.state}, heartbeat={self.heartbeat_interval_sec:.1f}s, "
            f"status={self.status_interval_sec:.1f}s, "
            f"mqtt={settings.host}:{settings.port}, tls={settings.use_tls})"
        )

    def _string_param(self, name: str) -> str:
        return str(self.get_parameter(name).value)

    def _float_param(self, name: str) -> float:
        return float(self.get_parameter(name).value)

    def _normalize_state(self, state: str) -> str:
        normalized = state.strip().upper()
        if normalized not in ROBOT_STATES:
            self.get_logger().warn(
                f"알 수 없는 로봇 상태 '{state}'를 IDLE로 대체"
            )
            return DEFAULT_INITIAL_STATE
        return normalized

    @property
    def position(self) -> dict[str, float]:
        return {"x": 0.0, "y": 0.0, "z": 0.0}

    @property
    def orientation(self) -> dict[str, float]:
        return {"yaw": 0.0}

    def _publish_heartbeat(self) -> None:
        payload = heartbeat_payload(
            robot_id=self.robot_id,
            robot_name=self.robot_name,
            state=self.state,
            plogging_id=self.plogging_id,
        )
        mid = self.mqtt.publish_json(self.topics.status, payload)
        self.get_logger().debug(
            f"heartbeat publish: message_id={payload['message_id']} "
            f"state={self.state} mid={mid}"
        )

    def _publish_robot_status(self) -> None:
        payload = robot_status_payload(
            robot_id=self.robot_id,
            robot_name=self.robot_name,
            state=self.state,
            plogging_id=self.plogging_id,
            battery_percent=None,
            position=self.position,
            orientation=self.orientation,
        )
        mid = self.mqtt.publish_json(self.topics.status, payload)
        self.get_logger().info(
            f"robot_status publish: message_id={payload['message_id']} "
            f"state={self.state} mid={mid}"
        )

    def destroy_node(self) -> bool:
        try:
            self.mqtt.disconnect()
        finally:
            return super().destroy_node()


def main() -> int:
    rclpy.init()
    try:
        node = RobotStatusPublisher()
    except Exception as e:
        print(f"[robot_status_publisher] 시작 실패: {e}", file=sys.stderr)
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
