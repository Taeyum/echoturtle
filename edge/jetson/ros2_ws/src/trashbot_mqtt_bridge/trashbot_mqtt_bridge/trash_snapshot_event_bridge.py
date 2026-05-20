"""Bridge /trash_snapshots metadata to MQTT trash_detected events with image_url."""

from __future__ import annotations

import json
import os
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Dict, Optional

import rclpy
from rclpy.node import Node
from std_msgs.msg import String

from trashbot_mqtt_bridge.media_uploader import (
    MediaUploadError,
    MediaUploadSettings,
    MediaUploader,
)
from trashbot_mqtt_bridge.mqtt_client import EchoTurtleMqttClient, MqttSettings
from trashbot_mqtt_bridge.mqtt_messages import trash_detected_payload
from trashbot_mqtt_bridge.mqtt_topics import RobotTopics


DEFAULT_INPUT_TOPIC = "/trash_snapshots"
DEFAULT_ROBOT_ID = "turtle_small_001"
DEFAULT_ROBOT_NAME = "작은 거북이"
DEFAULT_PLOGGING_ID = "plogging_dev_001"


def _as_bool(value: str | None, default: bool = False) -> bool:
    if value is None:
        return default
    return value.strip().lower() in {"1", "true", "yes", "on"}


@dataclass(frozen=True)
class SnapshotTrashEvent:
    trash_id: str
    trash_type: str
    confidence: float
    position: Dict[str, float]
    image_path: Optional[Path]


def parse_snapshot_event(payload: str) -> SnapshotTrashEvent:
    event = json.loads(payload)
    trash_id = str(event.get("trash_id") or "")
    trash_type = str(event.get("trash_type") or "")
    if not trash_id or not trash_type:
        raise ValueError("trash_id/trash_type is required")

    position = event.get("position") or {}
    parsed_position = {
        "x": float(position.get("x", 0.0)),
        "y": float(position.get("y", 0.0)),
        "z": float(position.get("z", 0.0)),
    }

    return SnapshotTrashEvent(
        trash_id=trash_id,
        trash_type=trash_type,
        confidence=float(event.get("confidence", 0.0)),
        position=parsed_position,
        image_path=_select_upload_image_path(event),
    )


def _select_upload_image_path(event: Dict[str, Any]) -> Optional[Path]:
    # service_crop is the user-facing image. debug_image_path is the unannotated
    # full frame fallback. Avoid debug_annotated_crop_path for backend display.
    for key in ("service_crop_path", "debug_image_path"):
        value = event.get(key)
        if value:
            return Path(str(value))
    return None


class TrashSnapshotEventBridge(Node):
    def __init__(self) -> None:
        super().__init__("trash_snapshot_event_bridge")

        self.declare_parameter("input_topic", DEFAULT_INPUT_TOPIC)
        self.declare_parameter("robot_id", os.getenv("ROBOT_ID", DEFAULT_ROBOT_ID))
        self.declare_parameter("robot_name", os.getenv("ROBOT_NAME", DEFAULT_ROBOT_NAME))
        self.declare_parameter(
            "plogging_id", os.getenv("PLOGGING_ID", DEFAULT_PLOGGING_ID)
        )
        self.declare_parameter(
            "upload_enabled",
            _as_bool(os.getenv("TRASH_PHOTO_UPLOAD_ENABLED"), False),
        )

        self.input_topic = self._string_param("input_topic")
        self.robot_id = self._string_param("robot_id")
        self.robot_name = self._string_param("robot_name")
        self.plogging_id = self._string_param("plogging_id")
        self.upload_enabled = self._bool_param("upload_enabled")
        self.topics = RobotTopics(self.robot_id)
        self.published_trash_ids: set[str] = set()

        upload_settings = MediaUploadSettings.from_env(enabled=self.upload_enabled)
        self.uploader = MediaUploader(upload_settings)

        mqtt_settings = MqttSettings.from_env(self.robot_id)
        self.mqtt = EchoTurtleMqttClient(mqtt_settings)
        self.mqtt.connect()

        self.sub = self.create_subscription(
            String,
            self.input_topic,
            self._on_snapshot,
            10,
        )

        self.get_logger().info(
            "trash_snapshot_event_bridge 시작: "
            f"{self.input_topic} -> {self.topics.events} "
            f"(robot_id={self.robot_id}, plogging_id={self.plogging_id}, "
            f"upload_enabled={self.upload_enabled}, "
            f"mqtt={mqtt_settings.host}:{mqtt_settings.port}, "
            f"tls={mqtt_settings.use_tls})"
        )

    def _string_param(self, name: str) -> str:
        return self.get_parameter(name).get_parameter_value().string_value

    def _bool_param(self, name: str) -> bool:
        return self.get_parameter(name).get_parameter_value().bool_value

    def _on_snapshot(self, msg: String) -> None:
        try:
            snapshot = parse_snapshot_event(msg.data)
        except (json.JSONDecodeError, TypeError, ValueError) as exc:
            self.get_logger().warn(f"trash snapshot metadata 무시: {exc}")
            return

        if snapshot.trash_id in self.published_trash_ids:
            self.get_logger().debug(
                f"이미 publish한 trash_id 무시: {snapshot.trash_id}"
            )
            return

        image_url = self._upload_snapshot_image(snapshot)
        payload = trash_detected_payload(
            robot_id=self.robot_id,
            robot_name=self.robot_name,
            plogging_id=self.plogging_id,
            trash_id=snapshot.trash_id,
            trash_type=snapshot.trash_type,
            confidence=snapshot.confidence,
            position=snapshot.position,
            image_url=image_url,
        )

        try:
            mid = self.mqtt.publish_json(self.topics.events, payload)
        except Exception as exc:
            self.get_logger().error(
                f"trash_detected publish 실패: trash_id={snapshot.trash_id} error={exc}"
            )
            return

        self.published_trash_ids.add(snapshot.trash_id)
        self.get_logger().info(
            f"trash_detected publish: message_id={payload['message_id']} "
            f"trash_id={snapshot.trash_id} type={snapshot.trash_type} "
            f"conf={snapshot.confidence:.3f} "
            f"image_url={'yes' if image_url else 'no'} mid={mid}"
        )

    def _upload_snapshot_image(self, snapshot: SnapshotTrashEvent) -> Optional[str]:
        if not self.upload_enabled:
            self.get_logger().info(
                "trash photo upload 비활성화: "
                "TRASH_PHOTO_UPLOAD_ENABLED=false"
            )
            return None

        if snapshot.image_path is None:
            self.get_logger().warn(
                f"trash photo upload 생략: image path 없음 trash_id={snapshot.trash_id}"
            )
            return None

        try:
            jpeg_bytes = snapshot.image_path.read_bytes()
        except OSError as exc:
            self.get_logger().warn(
                "trash photo upload 실패: "
                f"image read error path={snapshot.image_path} error={exc}"
            )
            return None

        try:
            result = self.uploader.upload_jpeg(self.robot_id, jpeg_bytes)
        except MediaUploadError as exc:
            self.get_logger().warn(f"trash photo upload 실패: {exc}")
            return None

        self.get_logger().info(
            "trash photo upload 성공: "
            f"object_key={result.object_key or '(unknown)'} "
            f"image_url={result.image_url}"
        )
        return result.image_url

    def destroy_node(self) -> bool:
        try:
            self.mqtt.disconnect()
        finally:
            return super().destroy_node()


def main() -> int:
    rclpy.init()
    try:
        node = TrashSnapshotEventBridge()
    except Exception as exc:
        print(f"[trash_snapshot_event_bridge] 시작 실패: {exc}", file=sys.stderr)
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
