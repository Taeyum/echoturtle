#!/usr/bin/env python3
"""
RealSense + YOLO 쓰레기 탐지 및 3D 좌표 발행 ROS2 노드

구독 토픽:
  /camera/camera/color/image_raw                   (sensor_msgs/Image)
  /camera/camera/aligned_depth_to_color/image_raw  (sensor_msgs/Image)
  /camera/camera/color/camera_info                 (sensor_msgs/CameraInfo)

발행 토픽:
  /detected_objects                                (vision_msgs/Detection3DArray)
  /trash_detector/heartbeat                        (std_msgs/Header, 1Hz)

각 프레임에서 YOLO로 객체를 탐지하고 bounding box 중심의 (x, y, z)[m] 좌표를
/detected_objects 토픽으로 발행합니다. frame_id는 camera_color_optical_frame.

탐지가 0건이거나 depth 유효 범위 밖(< min_depth 또는 > max_depth)이면 /detected_objects는
발행하지 않고, /trash_detector/heartbeat가 1Hz로 노드 생존 신호를 따로 발행합니다.
D435i 기준 권장 범위: 0.3m ~ 3.0m

⚠️ 카메라 실행 시 align_depth.enable:=true 필수
  ros2 launch realsense2_camera rs_launch.py align_depth.enable:=true

실행:
  python realsense_3d_publisher.py --no-display
  python realsense_3d_publisher.py --no-display --model models/yolo26s.engine --imgsz 1024
  python realsense_3d_publisher.py --debug-depth --min-depth 0.3 --max-depth 3.0
"""

import argparse
import json
import sys
import time
from collections import deque
from pathlib import Path
from typing import Optional

import cv2
import numpy as np
import rclpy
from cv_bridge import CvBridge, CvBridgeError
from rclpy.node import Node
from rclpy.qos import (DurabilityPolicy, QoSProfile, ReliabilityPolicy,
                       qos_profile_sensor_data)
from sensor_msgs.msg import CameraInfo, Image
from std_msgs.msg import Header, String
from vision_msgs.msg import Detection3D, Detection3DArray, ObjectHypothesisWithPose

DEPTH_FRAME_ID = "camera_color_optical_frame"
HEARTBEAT_TOPIC = "/trash_detector/heartbeat"
HEARTBEAT_PERIOD_SEC = 1.0


def sample_depth(depth_img: np.ndarray,
                 x1: int, y1: int, x2: int, y2: int,
                 shrink: float = 0.5, percentile: int = 25,
                 debug: bool = False) -> tuple[float, Optional[dict]]:
    """bbox를 shrink 비율로 축소한 중심 영역에서 depth 하위 percentile 반환 (m).

    축소: bbox 가장자리는 배경/desk 픽셀을 포함할 수 있으므로 안쪽만 사용.
    percentile: 투명 물체는 IR이 통과해 배경값이 섞이므로 하위값을 우선.
    """
    h, w = depth_img.shape
    bw, bh = x2 - x1, y2 - y1
    mx, my = bw * (1 - shrink) / 2, bh * (1 - shrink) / 2
    rx0, rx1 = max(int(x1 + mx), 0), min(int(x2 - mx), w - 1)
    ry0, ry1 = max(int(y1 + my), 0), min(int(y2 - my), h - 1)

    patch = depth_img[ry0:ry1 + 1, rx0:rx1 + 1]
    valid = patch[patch > 0]
    if valid.size == 0:
        return 0.0, ({"valid": 0, "total": patch.size} if debug else None)

    z = float(np.percentile(valid, percentile)) / 1000.0
    stats = None
    if debug:
        stats = {
            "valid": int(valid.size),
            "total": int(patch.size),
            "min": float(valid.min()) / 1000.0,
            "p10": float(np.percentile(valid, 10)) / 1000.0,
            "p25": float(np.percentile(valid, 25)) / 1000.0,
            "p50": float(np.percentile(valid, 50)) / 1000.0,
            "p75": float(np.percentile(valid, 75)) / 1000.0,
            "max": float(valid.max()) / 1000.0,
        }
    return z, stats


def deproject(u: int, v: int, z: float, fx: float, fy: float,
              ppx: float, ppy: float) -> tuple[float, float, float]:
    """픽셀 (u, v) + depth z[m] → 카메라 좌표계 3D 포인트 (x, y, z)[m]."""
    x = (u - ppx) * z / fx
    y = (v - ppy) * z / fy
    return x, y, z


def draw_3d_label(img: np.ndarray, cx: int, cy: int,
                  label: str, xyz: tuple[float, float, float]) -> None:
    x, y, z = xyz
    text = (f"{label} ({x:+.2f}, {y:+.2f}, {z:.2f})m"
            if z > 0 else f"{label} depth:N/A")
    (tw, th), baseline = cv2.getTextSize(text, cv2.FONT_HERSHEY_SIMPLEX, 0.5, 1)
    tx, ty = cx - tw // 2, cy - 8
    cv2.rectangle(img, (tx - 2, ty - th - 2), (tx + tw + 2, ty + baseline), (0, 0, 0), -1)
    cv2.putText(img, text, (tx, ty), cv2.FONT_HERSHEY_SIMPLEX, 0.5, (0, 255, 255), 1)
    cv2.circle(img, (cx, cy), 4, (0, 255, 255), -1)


class TrashDetector(Node):
    def __init__(self, model_name: str, conf: float,
                 imgsz: int, device: str, no_display: bool = False,
                 display_scale: float = 1.0, display_every_n: int = 1,
                 depth_percentile: int = 25,
                 debug_depth: bool = False,
                 min_depth: float = 0.3, max_depth: float = 3.0,
                 agnostic_nms: bool = True,
                 allowed_classes: Optional[set] = None,
                 color_topic: str = "/camera/camera/color/image_raw",
                 depth_topic: str = "/camera/camera/aligned_depth_to_color/image_raw",
                 camera_info_topic: str = "/camera/camera/color/camera_info",
                 detection_2d_topic: str = "/detected_objects_2d") -> None:
        super().__init__("trash_detector")

        from ultralytics import YOLO
        self.model = YOLO(model_name, task='detect')
        if not model_name.endswith(('.engine', '.onnx')):
            self.model.to(device)
        self.conf = conf
        self.imgsz = imgsz
        self.no_display = no_display
        self.display_scale = display_scale
        self.display_every_n = max(1, display_every_n)
        self.depth_percentile = depth_percentile
        self.debug_depth = debug_depth
        self.min_depth = min_depth
        self.max_depth = max_depth
        self.agnostic_nms = agnostic_nms
        self.allowed_classes = allowed_classes
        self.detection_2d_topic = detection_2d_topic
        self.bridge = CvBridge()

        self.latest_depth: Optional[np.ndarray] = None
        self.intrinsics: Optional[dict] = None  # fx, fy, ppx, ppy

        self.frame_times: deque[float] = deque(maxlen=30)
        self.frame_index = 0

        self.det_pub = self.create_publisher(Detection3DArray, "/detected_objects", 10)
        self.det_2d_pub = self.create_publisher(String, self.detection_2d_topic, 10)
        self.heartbeat_pub = self.create_publisher(Header, HEARTBEAT_TOPIC, 10)
        self.create_timer(HEARTBEAT_PERIOD_SEC, self._publish_heartbeat)

        info_qos = QoSProfile(
            depth=1,
            reliability=ReliabilityPolicy.RELIABLE,
            durability=DurabilityPolicy.VOLATILE,
        )

        self.create_subscription(Image, color_topic,
                                 self._color_cb, qos_profile_sensor_data)
        self.create_subscription(Image, depth_topic,
                                 self._depth_cb, qos_profile_sensor_data)
        self.create_subscription(CameraInfo, camera_info_topic,
                                 self._info_cb, info_qos)

        self.get_logger().info(
            f"모델: {model_name}  conf={conf}  imgsz={imgsz}  device={device}  "
            f"depth=[{min_depth}, {max_depth}]m  "
            f"display={'off' if no_display else 'on'} every={self.display_every_n}  "
            f"agnostic_nms={self.agnostic_nms}"
        )
        self.get_logger().info(
            f"topics: color={color_topic} depth={depth_topic} camera_info={camera_info_topic}"
        )
        self.get_logger().info(f"2D detection metadata topic: {self.detection_2d_topic}")
        self.get_logger().info("q: 종료 | d: 깊이 맵 토글")

        self.show_depth = False

    def _publish_heartbeat(self) -> None:
        hb = Header()
        hb.stamp = self.get_clock().now().to_msg()
        hb.frame_id = "trash_detector"
        self.heartbeat_pub.publish(hb)

    def _depth_cb(self, msg: Image) -> None:
        try:
            self.latest_depth = self.bridge.imgmsg_to_cv2(msg, desired_encoding="passthrough")
        except CvBridgeError as e:
            self.get_logger().warn(f"depth 변환 실패: {e}")

    def _info_cb(self, msg: CameraInfo) -> None:
        if self.intrinsics is None:
            k = msg.k
            self.intrinsics = {"fx": k[0], "fy": k[4], "ppx": k[2], "ppy": k[5]}
            self.get_logger().info(
                f"intrinsics 수신: fx={k[0]:.1f} fy={k[4]:.1f} "
                f"cx={k[2]:.1f} cy={k[5]:.1f}"
            )

    def _stamp_to_sec(self, stamp) -> float:
        return float(stamp.sec) + float(stamp.nanosec) / 1_000_000_000.0

    def _color_cb(self, msg: Image) -> None:
        if self.latest_depth is None or self.intrinsics is None:
            return

        t_start = time.perf_counter()

        try:
            color_img = self.bridge.imgmsg_to_cv2(msg, desired_encoding="bgr8")
        except CvBridgeError as e:
            self.get_logger().warn(f"color 변환 실패: {e}")
            return

        if self.latest_depth.shape[:2] != color_img.shape[:2]:
            self.get_logger().warn(
                f"depth/color shape 불일치: depth={self.latest_depth.shape[:2]} "
                f"color={color_img.shape[:2]} — align_depth.enable:=true 확인"
            )
            return

        results = self.model(
            color_img,
            imgsz=self.imgsz,
            conf=self.conf,
            agnostic_nms=self.agnostic_nms,
            verbose=False,
        )
        self.frame_index += 1
        should_display = (
            not self.no_display
            and self.frame_index % self.display_every_n == 0
        )
        annotated = results[0].plot() if should_display else None

        now = time.perf_counter()
        self.frame_times.append(now)
        if len(self.frame_times) >= 2:
            elapsed = self.frame_times[-1] - self.frame_times[0]
            fps = (len(self.frame_times) - 1) / elapsed if elapsed > 0 else 0.0
        else:
            fps = 0.0
        frame_ms = (now - t_start) * 1000.0
        speed = getattr(results[0], "speed", {}) or {}
        preprocess_ms = float(speed.get("preprocess", 0.0) or 0.0)
        inference_ms = float(speed.get("inference", 0.0) or 0.0)
        postprocess_ms = float(speed.get("postprocess", 0.0) or 0.0)

        n_det = len(results[0].boxes)
        self.get_logger().debug(
            f"FPS: {fps:5.1f}  {frame_ms:5.1f}ms/frame  "
            f"infer={inference_ms:5.1f}ms  | {n_det} detection"
            + ("s" if n_det != 1 else "")
        )

        det_array = Detection3DArray()
        det_array.header.stamp = msg.header.stamp
        det_array.header.frame_id = DEPTH_FRAME_ID
        detections_2d = []

        for box in results[0].boxes:
            x1, y1, x2, y2 = box.xyxy[0].cpu().numpy().astype(int)
            cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
            class_name = self.model.names[int(box.cls[0])]
            conf_score = float(box.conf[0])

            z, stats = sample_depth(self.latest_depth, x1, y1, x2, y2,
                                    percentile=self.depth_percentile,
                                    debug=self.debug_depth)
            xyz = deproject(cx, cy, z, **self.intrinsics) if z > 0 else (0.0, 0.0, 0.0)

            if annotated is not None:
                draw_3d_label(annotated, cx, cy, class_name, xyz)

            if z > 0:
                self.get_logger().debug(
                    f"  └ {class_name}  ({xyz[0]:+.3f}, {xyz[1]:+.3f}, {xyz[2]:.3f}) m"
                )
                if stats and stats["valid"] > 0:
                    self.get_logger().debug(
                        f"     stats: valid={stats['valid']}/{stats['total']} "
                        f"min={stats['min']:.2f} p10={stats['p10']:.2f} "
                        f"p25={stats['p25']:.2f} p50={stats['p50']:.2f} "
                        f"p75={stats['p75']:.2f} max={stats['max']:.2f}"
                    )

            if self.allowed_classes and class_name not in self.allowed_classes:
                self.get_logger().debug(f"  └ {class_name} — 필터 제외")
                continue

            if self.min_depth <= z <= self.max_depth:
                detections_2d.append({
                    "class_name": class_name,
                    "confidence": conf_score,
                    "bbox": {
                        "x1": int(x1),
                        "y1": int(y1),
                        "x2": int(x2),
                        "y2": int(y2),
                    },
                    "center_px": {"x": int(cx), "y": int(cy)},
                    "position": {"x": xyz[0], "y": xyz[1], "z": xyz[2]},
                    "depth_m": z,
                })
                det = Detection3D()
                det.header = det_array.header
                hyp = ObjectHypothesisWithPose()
                hyp.hypothesis.class_id = class_name
                hyp.hypothesis.score = conf_score
                det.results.append(hyp)
                det.bbox.center.position.x = xyz[0]
                det.bbox.center.position.y = xyz[1]
                det.bbox.center.position.z = xyz[2]
                det.bbox.center.orientation.w = 1.0
                det_array.detections.append(det)
            else:
                reason = ("depth 측정 실패 (z=0)" if z == 0
                          else f"범위 [{self.min_depth}, {self.max_depth}] 밖")
                self.get_logger().debug(
                    f"  └ {class_name} z={z:.2f}m — {reason}, 미발행"
                )

        if det_array.detections:
            self.det_pub.publish(det_array)
            event = {
                "stamp_sec": self._stamp_to_sec(msg.header.stamp),
                "frame_id": DEPTH_FRAME_ID,
                "image_width": int(color_img.shape[1]),
                "image_height": int(color_img.shape[0]),
                "performance": {
                    "fps": fps,
                    "frame_ms": frame_ms,
                    "preprocess_ms": preprocess_ms,
                    "inference_ms": inference_ms,
                    "postprocess_ms": postprocess_ms,
                    "detections_total": n_det,
                    "detections_published": len(detections_2d),
                },
                "detections": detections_2d,
            }
            self.det_2d_pub.publish(String(data=json.dumps(event, ensure_ascii=False)))

        if should_display:
            cv2.putText(annotated, f"FPS: {fps:.1f}  ({frame_ms:.0f}ms/frame)",
                        (10, 30), cv2.FONT_HERSHEY_SIMPLEX, 0.8, (0, 255, 0), 2)

            if self.show_depth:
                depth_colormap = cv2.applyColorMap(
                    cv2.convertScaleAbs(self.latest_depth, alpha=0.03), cv2.COLORMAP_JET
                )
                display = np.hstack([annotated, depth_colormap])
            else:
                display = annotated

            if self.display_scale != 1.0:
                h, w = display.shape[:2]
                display = cv2.resize(display, (int(w * self.display_scale),
                                               int(h * self.display_scale)))
            cv2.imshow("Trash Detector | RealSense", display)
            key = cv2.waitKey(1) & 0xFF
            if key == ord("q"):
                rclpy.try_shutdown()
            elif key == ord("d"):
                self.show_depth = not self.show_depth


def main() -> int:
    parser = argparse.ArgumentParser()
    _default_model = str(Path(__file__).resolve().parent.parent / "models" / "yolo26n.pt")
    parser.add_argument("--model", default=_default_model)
    parser.add_argument("--conf", type=float, default=0.25)
    parser.add_argument("--imgsz", type=int, default=320)
    parser.add_argument("--device", type=str, default="cuda")
    parser.add_argument("--no-display", action="store_true")
    parser.add_argument("--display-scale", type=float, default=0.5)
    parser.add_argument("--display-every-n", type=int, default=1,
                        help="화면 표시를 N프레임마다 한 번만 갱신 (추론/발행은 매 프레임 수행)")
    parser.add_argument("--depth-percentile", type=int, default=25)
    parser.add_argument("--debug-depth", action="store_true")
    parser.add_argument("--min-depth", type=float, default=0.3)
    parser.add_argument("--max-depth", type=float, default=3.0)
    parser.add_argument(
        "--agnostic-nms",
        action=argparse.BooleanOptionalAction,
        default=True,
        help=(
            "클래스와 무관하게 겹치는 bbox를 NMS 처리. "
            "같은 물체가 여러 클래스로 중복 표시되는 것을 줄임"
        ),
    )
    parser.add_argument("--classes", nargs="*", default=None,
                        help="허용할 클래스명 목록 (미지정 시 전체). 예: --classes bottle can")
    parser.add_argument("--color-topic", default="/camera/camera/color/image_raw")
    parser.add_argument("--depth-topic", default="/camera/camera/aligned_depth_to_color/image_raw")
    parser.add_argument("--camera-info-topic", default="/camera/camera/color/camera_info")
    parser.add_argument("--detection-2d-topic", default="/detected_objects_2d")
    args, ros_args = parser.parse_known_args()

    allowed = set(args.classes) if args.classes else None
    rclpy.init(args=ros_args or None)
    try:
        node = TrashDetector(args.model, args.conf,
                             args.imgsz, args.device, args.no_display,
                             args.display_scale, args.display_every_n,
                             args.depth_percentile,
                             args.debug_depth, args.min_depth, args.max_depth,
                             args.agnostic_nms,
                             allowed,
                             args.color_topic, args.depth_topic,
                             args.camera_info_topic,
                             args.detection_2d_topic)
    except Exception as e:
        print(f"[trash_detector] 시작 실패: {e}", file=sys.stderr)
        rclpy.shutdown()
        return 1

    try:
        rclpy.spin(node)
    except KeyboardInterrupt:
        pass
    finally:
        node.destroy_node()
        rclpy.try_shutdown()
        cv2.destroyAllWindows()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
