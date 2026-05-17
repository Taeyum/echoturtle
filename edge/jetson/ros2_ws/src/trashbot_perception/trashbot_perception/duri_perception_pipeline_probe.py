#!/usr/bin/env python3
"""Probe Duri object-detection topics and TF wiring.

The probe is intentionally read-only. It subscribes to camera, detection,
aggregation, RTAB-Map, and TF data so a laptop or Jetson terminal can quickly
tell where the perception pipeline is blocked.
"""

import argparse
import math
import sys
import time
from dataclasses import dataclass
from typing import Optional

import rclpy
from rclpy.duration import Duration
from rclpy.node import Node
from rclpy.qos import HistoryPolicy, QoSProfile, ReliabilityPolicy, qos_profile_sensor_data
from sensor_msgs.msg import CameraInfo, Image
from std_msgs.msg import Header
from tf2_ros import Buffer, TransformException, TransformListener

try:
    from vision_msgs.msg import Detection3DArray
except ImportError:  # pragma: no cover - optional in lightweight laptop envs
    Detection3DArray = None

try:
    from rtabmap_msgs.msg import OdomInfo
except ImportError:  # pragma: no cover - optional in non-RTAB-Map test envs
    OdomInfo = None


CAMERA_COLOR_TOPIC = "/camera/camera/color/image_raw"
CAMERA_DEPTH_TOPIC = "/camera/camera/aligned_depth_to_color/image_raw"
CAMERA_INFO_TOPIC = "/camera/camera/color/camera_info"
HEARTBEAT_TOPIC = "/trash_detector/heartbeat"
DETECTIONS_TOPIC = "/detected_objects"
MAP_DETECTIONS_TOPIC = "/detected_objects_map"
CONFIRMED_TOPIC = "/confirmed_trash"
ODOM_INFO_TOPIC = "/rtabmap/odom_info"


@dataclass
class DetectionSummary:
    topic: str
    frame_id: str
    count: int
    class_id: str
    score: float
    x: float
    y: float
    z: float


class DuriPerceptionPipelineProbe(Node):
    def __init__(self, watch_seconds: float, target_frame: str, camera_frame: str) -> None:
        super().__init__("duri_perception_pipeline_probe")
        self.watch_seconds = watch_seconds
        self.target_frame = target_frame
        self.camera_frame = camera_frame

        self.tf_buffer = Buffer()
        self.tf_listener = TransformListener(self.tf_buffer, self)

        self.start_time = time.monotonic()
        self.last_print_time = 0.0
        self.done = False

        self.counts = {
            CAMERA_COLOR_TOPIC: 0,
            CAMERA_DEPTH_TOPIC: 0,
            CAMERA_INFO_TOPIC: 0,
            HEARTBEAT_TOPIC: 0,
            DETECTIONS_TOPIC: 0,
            MAP_DETECTIONS_TOPIC: 0,
            CONFIRMED_TOPIC: 0,
            ODOM_INFO_TOPIC: 0,
        }
        self.first_seen = {}
        self.last_camera_size: Optional[tuple[int, int]] = None
        self.last_depth_size: Optional[tuple[int, int]] = None
        self.last_detection: Optional[DetectionSummary] = None
        self.last_map_detection: Optional[DetectionSummary] = None
        self.last_confirmed: Optional[DetectionSummary] = None
        self.last_odom_info = None
        self.tf_ok = {
            f"{target_frame}->base_footprint": False,
            f"{target_frame}->{camera_frame}": False,
        }
        self.tf_error = {
            f"{target_frame}->base_footprint": "",
            f"{target_frame}->{camera_frame}": "",
        }

        reliable_qos = QoSProfile(
            history=HistoryPolicy.KEEP_LAST,
            depth=10,
            reliability=ReliabilityPolicy.RELIABLE,
        )
        best_effort_qos = QoSProfile(
            history=HistoryPolicy.KEEP_LAST,
            depth=10,
            reliability=ReliabilityPolicy.BEST_EFFORT,
        )

        self.create_subscription(Image, CAMERA_COLOR_TOPIC, self._image_cb(CAMERA_COLOR_TOPIC), qos_profile_sensor_data)
        self.create_subscription(Image, CAMERA_DEPTH_TOPIC, self._image_cb(CAMERA_DEPTH_TOPIC), qos_profile_sensor_data)
        self.create_subscription(CameraInfo, CAMERA_INFO_TOPIC, self._camera_info_cb, reliable_qos)
        self.create_subscription(Header, HEARTBEAT_TOPIC, self._simple_cb(HEARTBEAT_TOPIC), reliable_qos)
        if Detection3DArray is not None:
            self.create_subscription(Detection3DArray, DETECTIONS_TOPIC, self._detection_cb(DETECTIONS_TOPIC), reliable_qos)
            self.create_subscription(
                Detection3DArray, MAP_DETECTIONS_TOPIC, self._detection_cb(MAP_DETECTIONS_TOPIC), reliable_qos
            )
            self.create_subscription(Detection3DArray, CONFIRMED_TOPIC, self._detection_cb(CONFIRMED_TOPIC), reliable_qos)
        else:
            self.get_logger().warning("vision_msgs is not available; detection topic probes are disabled.")
        if OdomInfo is not None:
            self.create_subscription(OdomInfo, ODOM_INFO_TOPIC, self._odom_info_cb, best_effort_qos)

        self.timer = self.create_timer(1.0, self._on_timer)

    def _mark(self, topic: str) -> None:
        self.counts[topic] += 1
        self.first_seen.setdefault(topic, time.monotonic() - self.start_time)

    def _simple_cb(self, topic: str):
        def _cb(_msg):
            self._mark(topic)

        return _cb

    def _image_cb(self, topic: str):
        def _cb(msg: Image):
            self._mark(topic)
            size = (int(msg.width), int(msg.height))
            if topic == CAMERA_COLOR_TOPIC:
                self.last_camera_size = size
            elif topic == CAMERA_DEPTH_TOPIC:
                self.last_depth_size = size

        return _cb

    def _camera_info_cb(self, msg: CameraInfo) -> None:
        self._mark(CAMERA_INFO_TOPIC)
        self.last_camera_size = (int(msg.width), int(msg.height))

    def _detection_cb(self, topic: str):
        def _cb(msg):
            self._mark(topic)
            summary = self._summarize_detection(topic, msg)
            if summary is None:
                return
            if topic == DETECTIONS_TOPIC:
                self.last_detection = summary
            elif topic == MAP_DETECTIONS_TOPIC:
                self.last_map_detection = summary
            elif topic == CONFIRMED_TOPIC:
                self.last_confirmed = summary

        return _cb

    def _odom_info_cb(self, msg) -> None:
        self._mark(ODOM_INFO_TOPIC)
        self.last_odom_info = msg

    @staticmethod
    def _summarize_detection(topic: str, msg) -> Optional[DetectionSummary]:
        if not msg.detections:
            return DetectionSummary(topic, msg.header.frame_id, 0, "none", 0.0, math.nan, math.nan, math.nan)

        det = msg.detections[0]
        class_id = "unknown"
        score = 0.0
        if det.results:
            class_id = det.results[0].hypothesis.class_id
            score = float(det.results[0].hypothesis.score)
        pos = det.bbox.center.position
        return DetectionSummary(
            topic=topic,
            frame_id=msg.header.frame_id,
            count=len(msg.detections),
            class_id=class_id,
            score=score,
            x=float(pos.x),
            y=float(pos.y),
            z=float(pos.z),
        )

    def _check_tf(self, child_frame: str) -> None:
        key = f"{self.target_frame}->{child_frame}"
        try:
            self.tf_buffer.lookup_transform(
                self.target_frame,
                child_frame,
                rclpy.time.Time(),
                timeout=Duration(seconds=0.05),
            )
            self.tf_ok[key] = True
            self.tf_error[key] = ""
        except TransformException as exc:
            self.tf_error[key] = str(exc)

    def _on_timer(self) -> None:
        elapsed = time.monotonic() - self.start_time
        self._check_tf("base_footprint")
        self._check_tf(self.camera_frame)
        self._print_live(elapsed)
        sys.stdout.flush()
        if elapsed >= self.watch_seconds:
            self._print_summary()
            sys.stdout.flush()
            self.done = True

    def _print_detection(self, label: str, summary: Optional[DetectionSummary]) -> None:
        if summary is None:
            print(f"{label}: none")
            return
        if summary.count == 0:
            print(f"{label}: empty frame={summary.frame_id}")
            return
        print(
            f"{label}: n={summary.count} frame={summary.frame_id} "
            f"class={summary.class_id} score={summary.score:.2f} "
            f"pos=({summary.x:.2f},{summary.y:.2f},{summary.z:.2f})"
        )

    def _print_live(self, elapsed: float) -> None:
        print(f"=== t={elapsed:.0f}s ===")
        print(
            "counts: "
            f"color={self.counts[CAMERA_COLOR_TOPIC]} "
            f"depth={self.counts[CAMERA_DEPTH_TOPIC]} "
            f"info={self.counts[CAMERA_INFO_TOPIC]} "
            f"heartbeat={self.counts[HEARTBEAT_TOPIC]} "
            f"det={self.counts[DETECTIONS_TOPIC]} "
            f"det_map={self.counts[MAP_DETECTIONS_TOPIC]} "
            f"confirmed={self.counts[CONFIRMED_TOPIC]}"
        )
        print(f"image_size: color/info={self.last_camera_size} depth={self.last_depth_size}")
        for key in self.tf_ok:
            status = "OK" if self.tf_ok[key] else "WAIT"
            print(f"tf {key}: {status}")
        if self.last_odom_info is not None:
            print(
                "rtabmap: "
                f"lost={self.last_odom_info.lost} "
                f"matches={self.last_odom_info.matches} "
                f"inliers={self.last_odom_info.inliers} "
                f"features={self.last_odom_info.features}"
            )
        self._print_detection("/detected_objects", self.last_detection)
        self._print_detection("/detected_objects_map", self.last_map_detection)
        self._print_detection("/confirmed_trash", self.last_confirmed)

    def _print_summary(self) -> None:
        print("=== summary ===")
        for topic, count in self.counts.items():
            seen = self.first_seen.get(topic)
            suffix = f" first_seen={seen:.1f}s" if seen is not None else " never_seen"
            print(f"{topic}: {count}{suffix}")
        for key, ok in self.tf_ok.items():
            if ok:
                print(f"{key}: OK")
            else:
                print(f"{key}: FAIL {self.tf_error[key]}")
        print("=== diagnosis ===")
        if Detection3DArray is None:
            print("[DIAG] vision_msgs is missing in this environment. Detection topics cannot be decoded here.")
        if self.counts[CAMERA_COLOR_TOPIC] == 0 or self.counts[CAMERA_DEPTH_TOPIC] == 0:
            print("[DIAG] Camera RGB-D topics are missing. Start/inspect the RealSense stack first.")
        elif self.counts[CAMERA_INFO_TOPIC] == 0:
            print("[DIAG] Camera images exist, but camera_info is missing. 3D projection cannot run.")
        elif self.counts[HEARTBEAT_TOPIC] == 0:
            print("[DIAG] Detector heartbeat is missing. Start realsense_3d_publisher or ai_pipeline.")
        elif self.counts[DETECTIONS_TOPIC] == 0:
            print("[DIAG] Detector is alive but no /detected_objects arrived. Check model path, classes, confidence, and depth range.")
        elif self.counts[MAP_DETECTIONS_TOPIC] == 0:
            print("[DIAG] Camera-frame detections arrived, but map-frame detections did not. Focus on TF map->camera_color_optical_frame.")
        elif self.counts[CONFIRMED_TOPIC] == 0:
            print("[DIAG] Map-frame detections arrived, but no confirmed trash yet. Check confirm_threshold_n and pose jitter.")
        else:
            print("[DIAG] Full perception pipeline reached /confirmed_trash.")


def main(args=None) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--watch", type=float, default=20.0)
    parser.add_argument("--target-frame", default="map")
    parser.add_argument("--camera-frame", default="camera_color_optical_frame")
    parsed, ros_args = parser.parse_known_args(args)

    rclpy.init(args=ros_args or None)
    node = DuriPerceptionPipelineProbe(parsed.watch, parsed.target_frame, parsed.camera_frame)
    try:
        while rclpy.ok() and not node.done:
            rclpy.spin_once(node, timeout_sec=0.1)
    except KeyboardInterrupt:
        pass
    finally:
        node.destroy_node()
        rclpy.try_shutdown()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
