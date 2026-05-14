#!/usr/bin/env python3
"""
/detected_objects_map → RViz MarkerArray 시각화 (테스트용)
"""

import rclpy
from rclpy.node import Node
from visualization_msgs.msg import Marker, MarkerArray
from vision_msgs.msg import Detection3DArray

INPUT_TOPIC = "/detected_objects_map"
OUTPUT_TOPIC = "/detection_markers"
MARKER_LIFETIME_SEC = 1


class DetectionVisualizer(Node):
    def __init__(self) -> None:
        super().__init__("detection_visualizer")
        self.sub = self.create_subscription(
            Detection3DArray, INPUT_TOPIC, self._cb, 10)
        self.pub = self.create_publisher(MarkerArray, OUTPUT_TOPIC, 10)
        self.get_logger().info(f"{INPUT_TOPIC} → {OUTPUT_TOPIC} 시각화 시작")

    def _cb(self, msg: Detection3DArray) -> None:
        array = MarkerArray()
        for i, det in enumerate(msg.detections):
            class_id = det.results[0].hypothesis.class_id if det.results else "unknown"
            score = det.results[0].hypothesis.score if det.results else 0.0

            m = Marker()
            m.header = msg.header
            m.ns = "detections"
            m.id = i
            m.type = Marker.SPHERE
            m.action = Marker.ADD
            m.pose.position = det.bbox.center.position
            m.pose.orientation.w = 1.0
            m.scale.x = m.scale.y = m.scale.z = 0.15
            m.color.a = 0.8
            m.color.r = 1.0
            m.color.g = 0.5
            m.color.b = 0.0
            m.lifetime.sec = MARKER_LIFETIME_SEC

            # 텍스트 라벨
            t = Marker()
            t.header = msg.header
            t.ns = "labels"
            t.id = i + 1000
            t.type = Marker.TEXT_VIEW_FACING
            t.action = Marker.ADD
            t.pose.position.x = det.bbox.center.position.x
            t.pose.position.y = det.bbox.center.position.y
            t.pose.position.z = det.bbox.center.position.z + 0.15
            t.pose.orientation.w = 1.0
            t.scale.z = 0.1
            t.color.a = 1.0
            t.color.r = t.color.g = t.color.b = 1.0
            t.text = f"{class_id} {score:.2f}"
            t.lifetime.sec = MARKER_LIFETIME_SEC

            array.markers.extend([m, t])

        self.pub.publish(array)


def main() -> int:
    rclpy.init()
    node = DetectionVisualizer()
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
