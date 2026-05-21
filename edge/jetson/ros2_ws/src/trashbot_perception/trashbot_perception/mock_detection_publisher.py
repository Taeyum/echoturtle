#!/usr/bin/env python3
"""
Mock 탐지 퍼블리셔 (Phase 6 검증용)

Gazebo에 3D 쓰레기 모델을 spawn하지 않는 대신, 맵 상 고정 위치에 가짜 쓰레기가
있다고 가정하고, 로봇이 그 근처에 오면 마치 탐지한 것처럼 /detected_objects_map
을 발행한다. trash_aggregator의 CANDIDATE → CONFIRMED 전이 검증용.

구독 토픽:
  /odom                            (nav_msgs/Odometry, frame: odom)

발행 토픽:
  /detected_objects_map            (vision_msgs/Detection3DArray, frame: map)
  /fake_trash_ground_truth         (visualization_msgs/MarkerArray, frame: map)
                                   — RViz에서 가짜 쓰레기 위치를 항상 보여주기 위한 시각화

가정:
  - 시뮬 환경: map ≡ odom (Phase 6 launch가 identity static TF 발행)
  - 그래서 odom 좌표를 그대로 map 좌표로 사용 (TF2 변환 생략)

실행:
  ros2 run trashbot_perception mock_detection_publisher
  ros2 run trashbot_perception mock_detection_publisher \\
    --ros-args -p detection_range_m:=1.5 -p publish_rate_hz:=10.0
"""

import math
import sys
from dataclasses import dataclass
from typing import List, Optional

import rclpy
from geometry_msgs.msg import Pose
from nav_msgs.msg import Odometry
from rclpy.node import Node
from vision_msgs.msg import (
    BoundingBox3D,
    Detection3D,
    Detection3DArray,
    ObjectHypothesisWithPose,
)
from visualization_msgs.msg import Marker, MarkerArray

ODOM_TOPIC = "/odom"
OUTPUT_TOPIC = "/detected_objects_map"
GROUND_TRUTH_TOPIC = "/fake_trash_ground_truth"
OUTPUT_FRAME = "map"

DEFAULT_DETECTION_RANGE_M = 1.0
DEFAULT_PUBLISH_RATE_HZ = 5.0
DEFAULT_SCORE = 0.85
DEFAULT_BBOX_SIZE_M = 0.1


@dataclass(frozen=True)
class FakeTrash:
    x: float
    y: float
    z: float
    yolo_class: str   # trash_aggregator의 YOLO_TO_API_TRASH_TYPE 키 (소문자)


# 맵 상 고정 가짜 쓰레기 배치. 로봇이 detection_range_m 이내 접근 시 탐지된 것처럼 발행됨.
# YOLO class label은 trash_aggregator.YOLO_TO_API_TRASH_TYPE에 있는 9클래스 키를 사용한다.
FAKE_TRASH_LAYOUT: List[FakeTrash] = [
    FakeTrash(x=2.0, y=0.0, z=0.0, yolo_class="bottle_cap"),
    FakeTrash(x=0.0, y=2.0, z=0.0, yolo_class="can"),
    FakeTrash(x=-2.0, y=-2.0, z=0.0, yolo_class="plastic_bottle"),
]


class MockDetectionPublisher(Node):
    def __init__(self) -> None:
        super().__init__("mock_detection_publisher")

        self.declare_parameter("detection_range_m", DEFAULT_DETECTION_RANGE_M)
        self.declare_parameter("publish_rate_hz", DEFAULT_PUBLISH_RATE_HZ)

        self.detection_range: float = (
            self.get_parameter("detection_range_m").get_parameter_value().double_value
        )
        publish_rate: float = (
            self.get_parameter("publish_rate_hz").get_parameter_value().double_value
        )

        self.robot_pose: Optional[Pose] = None

        self.sub = self.create_subscription(
            Odometry, ODOM_TOPIC, self._on_odom, 10
        )
        self.pub = self.create_publisher(
            Detection3DArray, OUTPUT_TOPIC, 10
        )
        self.gt_pub = self.create_publisher(
            MarkerArray, GROUND_TRUTH_TOPIC, 10
        )
        self.timer = self.create_timer(1.0 / publish_rate, self._on_timer)

        self.get_logger().info(
            f"mock_detection_publisher 시작: {ODOM_TOPIC} 구독 → {OUTPUT_TOPIC} 발행  "
            f"(range={self.detection_range}m, rate={publish_rate}Hz, "
            f"fake_trash={len(FAKE_TRASH_LAYOUT)}개)"
        )

    def _on_odom(self, msg: Odometry) -> None:
        self.robot_pose = msg.pose.pose

    def _on_timer(self) -> None:
        # Ground truth는 로봇 위치와 무관하게 항상 발행 (RViz에서 가짜 쓰레기 위치 표시)
        self._publish_ground_truth_markers()

        if self.robot_pose is None:
            return

        rx = self.robot_pose.position.x
        ry = self.robot_pose.position.y
        rz = self.robot_pose.position.z

        visible: List[FakeTrash] = [
            t for t in FAKE_TRASH_LAYOUT
            if math.sqrt((t.x - rx) ** 2 + (t.y - ry) ** 2 + (t.z - rz) ** 2)
            <= self.detection_range
        ]

        if not visible:
            return

        msg = Detection3DArray()
        msg.header.stamp = self.get_clock().now().to_msg()
        msg.header.frame_id = OUTPUT_FRAME

        for trash in visible:
            det = Detection3D()
            det.header = msg.header

            bbox = BoundingBox3D()
            bbox.center.position.x = trash.x
            bbox.center.position.y = trash.y
            bbox.center.position.z = trash.z
            bbox.center.orientation.w = 1.0  # identity
            bbox.size.x = DEFAULT_BBOX_SIZE_M
            bbox.size.y = DEFAULT_BBOX_SIZE_M
            bbox.size.z = DEFAULT_BBOX_SIZE_M
            det.bbox = bbox

            hyp = ObjectHypothesisWithPose()
            hyp.hypothesis.class_id = trash.yolo_class
            hyp.hypothesis.score = DEFAULT_SCORE
            hyp.pose.pose = bbox.center
            det.results.append(hyp)

            msg.detections.append(det)

        self.pub.publish(msg)
        self.get_logger().debug(
            f"발행: {len(visible)} detections  "
            f"(robot @ {rx:.2f}, {ry:.2f}, classes="
            f"{[t.yolo_class for t in visible]})"
        )

    def _publish_ground_truth_markers(self) -> None:
        """가짜 쓰레기 위치를 RViz 마커로 발행 (노란색 반투명)."""
        arr = MarkerArray()
        now = self.get_clock().now().to_msg()

        for i, trash in enumerate(FAKE_TRASH_LAYOUT):
            sphere = Marker()
            sphere.header.frame_id = OUTPUT_FRAME
            sphere.header.stamp = now
            sphere.ns = "fake_trash_ground_truth"
            sphere.id = i
            sphere.type = Marker.SPHERE
            sphere.action = Marker.ADD
            sphere.pose.position.x = trash.x
            sphere.pose.position.y = trash.y
            sphere.pose.position.z = trash.z
            sphere.pose.orientation.w = 1.0
            sphere.scale.x = sphere.scale.y = sphere.scale.z = 0.2
            sphere.color.r = 1.0
            sphere.color.g = 1.0
            sphere.color.b = 0.0
            sphere.color.a = 0.4  # 반투명 (탐지된 것보다 흐리게)
            arr.markers.append(sphere)

            label = Marker()
            label.header.frame_id = OUTPUT_FRAME
            label.header.stamp = now
            label.ns = "fake_trash_ground_truth_label"
            label.id = i + 1000
            label.type = Marker.TEXT_VIEW_FACING
            label.action = Marker.ADD
            label.pose.position.x = trash.x
            label.pose.position.y = trash.y
            label.pose.position.z = trash.z + 0.3
            label.pose.orientation.w = 1.0
            label.scale.z = 0.15
            label.color.r = 1.0
            label.color.g = 1.0
            label.color.b = 0.0
            label.color.a = 0.8
            label.text = f"GT: {trash.yolo_class}"
            arr.markers.append(label)

        self.gt_pub.publish(arr)


def main() -> int:
    rclpy.init()
    try:
        node = MockDetectionPublisher()
    except Exception as e:
        print(f"[mock_detection_publisher] 시작 실패: {e}", file=sys.stderr)
        rclpy.shutdown()
        return 1

    try:
        rclpy.spin(node)
    except KeyboardInterrupt:
        pass
    finally:
        node.destroy_node()
        rclpy.try_shutdown()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
