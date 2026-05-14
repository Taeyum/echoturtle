#!/usr/bin/env python3
"""
탐지 좌표 frame 변환 ROS2 노드 (Phase 5)

구독 토픽:
  /detected_objects                (vision_msgs/Detection3DArray, frame: camera_color_optical_frame)

발행 토픽:
  /detected_objects_map            (vision_msgs/Detection3DArray, frame: map)

Phase 4 publisher가 발행한 카메라 frame 좌표를 RTAB-MAP의 map frame으로 TF2 변환해
재발행합니다. 변환은 메시지의 stamp 시각 기준으로 수행 — TF2가 buffer에서 보간 처리.

⚠️ 사전 조건:
  - RTAB-MAP 실행 중 (map ↔ odom TF 발행)
  - robot_state_publisher 실행 중 (URDF 기반 정적 TF 발행)
  - 즉 map → camera_color_optical_frame 경로가 TF tree에 완성되어 있어야 함

검증:
  ros2 run tf2_tools view_frames        # TF tree 시각화
  ros2 run tf2_ros tf2_echo map camera_color_optical_frame

실행:
  python detection_transformer.py
  python detection_transformer.py --target-frame map
  python detection_transformer.py --ros-args --log-level debug
"""

import argparse
import sys

import rclpy
from geometry_msgs.msg import PointStamped
from rclpy.duration import Duration
from rclpy.node import Node
from rclpy.time import Time
from tf2_geometry_msgs import do_transform_point
from tf2_ros import Buffer, TransformException, TransformListener
from vision_msgs.msg import Detection3DArray

DEFAULT_TARGET_FRAME = "map"
INPUT_TOPIC = "/detected_objects"
OUTPUT_TOPIC = "/detected_objects_map"
LOOKUP_TIMEOUT_SEC = 0.1
WARN_THROTTLE_SEC = 5.0


class DetectionTransformer(Node):
    def __init__(self, target_frame: str) -> None:
        super().__init__("detection_transformer")
        self.target_frame = target_frame

        self.tf_buffer = Buffer()
        self.tf_listener = TransformListener(self.tf_buffer, self)

        self.sub = self.create_subscription(
            Detection3DArray, INPUT_TOPIC, self._cb, 10)
        self.pub = self.create_publisher(
            Detection3DArray, OUTPUT_TOPIC, 10)

        self.get_logger().info(
            f"transformer 시작: {INPUT_TOPIC} → {OUTPUT_TOPIC}  "
            f"(target_frame={target_frame})"
        )

    def _cb(self, msg: Detection3DArray) -> None:
        if not msg.detections:
            return

        source_frame = msg.header.frame_id
        try:
            tf = self.tf_buffer.lookup_transform(
                self.target_frame,
                source_frame,
                Time(),  # 최신 TF 사용 (handheld 테스트 시 timestamp 불일치 회피)
                timeout=Duration(seconds=LOOKUP_TIMEOUT_SEC),
            )
        except TransformException as e:
            self.get_logger().warn(
                f"TF lookup 실패: {source_frame} → {self.target_frame} ({e})",
                throttle_duration_sec=WARN_THROTTLE_SEC,
            )
            return

        out = Detection3DArray()
        out.header.stamp = msg.header.stamp
        out.header.frame_id = self.target_frame

        for det in msg.detections:
            pt = PointStamped()
            pt.header = msg.header
            pt.point = det.bbox.center.position
            transformed = do_transform_point(pt, tf)

            det.header.stamp = msg.header.stamp
            det.header.frame_id = self.target_frame
            det.bbox.center.position = transformed.point
            # orientation은 단위 쿼터니언 그대로 유지 (Phase 4 결정: 회전 정보 없음)
            out.detections.append(det)

        self.pub.publish(out)
        self.get_logger().debug(
            f"변환 완료: {len(out.detections)} detections "
            f"({source_frame} → {self.target_frame})"
        )


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--target-frame", default=DEFAULT_TARGET_FRAME)
    args, ros_args = parser.parse_known_args()

    rclpy.init(args=ros_args or None)
    try:
        node = DetectionTransformer(args.target_frame)
    except Exception as e:
        print(f"[detection_transformer] 시작 실패: {e}", file=sys.stderr)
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
