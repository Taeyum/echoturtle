#!/usr/bin/env python3
"""
RealSense + YOLO(pretrained) 페트병/유리병 3D 좌표 추출 ROS2 노드

구독 토픽:
  /camera/camera/color/image_raw            (sensor_msgs/Image)
  /camera/camera/aligned_depth_to_color/image_raw  (sensor_msgs/Image)
  /camera/camera/color/camera_info          (sensor_msgs/CameraInfo)

각 프레임에서 YOLO로 bottle 객체(COCO class 39)를 탐지하고
bounding box 중심의 (x, y, z)[m] 좌표를 화면과 로그에 출력합니다.

⚠️ 카메라 실행 시 align_depth.enable:=true 필수
  ros2 launch realsense2_camera rs_launch.py align_depth.enable:=true

  컬러 픽셀 (cx, cy)에서 depth 같은 좌표를 읽고 컬러 intrinsics로 deproject 하므로,
  depth가 컬러 좌표계에 정렬되어 있어야 수식이 성립함. false면 두 카메라 위치 차이
  (D435i 기준 ~5cm)만큼 좌표가 어긋나 z 값이 엉뚱한 곳을 가리킴.

실행:
  python realsense_3d_detect.py --debug-depth
  python realsense_3d_detect.py --no-display --imgsz 640 --conf 0.3 --debug-depth
"""

import argparse
import sys
import time
from collections import deque
from pathlib import Path
from typing import Optional

import cv2
import numpy as np
import rclpy
from cv_bridge import CvBridge
from rclpy.node import Node
from rclpy.qos import qos_profile_sensor_data
from sensor_msgs.msg import CameraInfo, Image

TARGET_CLASS_ID = 39  # COCO class 39 = bottle (페트병/유리병)
TARGET_LABEL = "bottle"


def sample_depth(depth_img: np.ndarray,
                 x1: int, y1: int, x2: int, y2: int,
                 shrink: float = 0.5, percentile: int = 25,
                 debug: bool = False) -> tuple[float, Optional[dict]]:
    """bbox를 shrink 비율로 축소한 중심 영역에서 depth 하위 percentile 반환 (m).

    축소: bbox 가장자리는 배경/desk 픽셀을 포함할 수 있으므로 안쪽만 사용.
    percentile: 투명 물체는 IR이 통과해 배경값이 섞이므로 하위값을 우선.
    debug: True 시 패치 통계(딕셔너리) 같이 반환.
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
                  xyz: tuple[float, float, float]) -> None:
    x, y, z = xyz
    text = (f"{TARGET_LABEL} ({x:+.2f}, {y:+.2f}, {z:.2f})m"
            if z > 0 else f"{TARGET_LABEL} depth:N/A")
    (tw, th), baseline = cv2.getTextSize(text, cv2.FONT_HERSHEY_SIMPLEX, 0.5, 1)
    tx, ty = cx - tw // 2, cy - 8
    cv2.rectangle(img, (tx - 2, ty - th - 2), (tx + tw + 2, ty + baseline), (0, 0, 0), -1)
    cv2.putText(img, text, (tx, ty), cv2.FONT_HERSHEY_SIMPLEX, 0.5, (0, 255, 255), 1)
    cv2.circle(img, (cx, cy), 4, (0, 255, 255), -1)


class Object3DDetector(Node):
    def __init__(self, model_name: str, conf: float,
                 imgsz: int, device: str, no_display: bool = False,
                 display_scale: float = 1.0, depth_percentile: int = 25,
                 debug_depth: bool = False) -> None:
        super().__init__("object_3d_detector")

        from ultralytics import YOLO
        self.model = YOLO(model_name, task='detect')
        if not model_name.endswith(('.engine', '.onnx')):
            self.model.to(device)
        self.conf = conf
        self.imgsz = imgsz
        self.no_display = no_display
        self.display_scale = display_scale
        self.depth_percentile = depth_percentile
        self.debug_depth = debug_depth
        self.bridge = CvBridge()

        self.latest_depth: Optional[np.ndarray] = None
        self.intrinsics: Optional[dict] = None  # fx, fy, ppx, ppy

        self.frame_times: deque[float] = deque(maxlen=30)  # 최근 30프레임 처리 시각

        self.create_subscription(Image, "/camera/camera/color/image_raw",
                                 self._color_cb, qos_profile_sensor_data)
        self.create_subscription(Image, "/camera/camera/aligned_depth_to_color/image_raw",
                                 self._depth_cb, qos_profile_sensor_data)
        self.create_subscription(CameraInfo, "/camera/camera/color/camera_info",
                                 self._info_cb, qos_profile_sensor_data)

        self.get_logger().info(f"모델: {model_name}  conf={conf}  imgsz={imgsz}  device={device}")
        self.get_logger().info("q: 종료 | d: 깊이 맵 토글")

        self.show_depth = False

    def _depth_cb(self, msg: Image) -> None:
        self.latest_depth = self.bridge.imgmsg_to_cv2(msg, desired_encoding="passthrough")

    def _info_cb(self, msg: CameraInfo) -> None:
        if self.intrinsics is None:
            k = msg.k
            self.intrinsics = {"fx": k[0], "fy": k[4], "ppx": k[2], "ppy": k[5]}
            self.get_logger().info(
                f"intrinsics 수신: fx={k[0]:.1f} fy={k[4]:.1f} "
                f"cx={k[2]:.1f} cy={k[5]:.1f}"
            )

    def _color_cb(self, msg: Image) -> None:
        if self.latest_depth is None or self.intrinsics is None:
            return

        t_start = time.perf_counter()

        color_img = self.bridge.imgmsg_to_cv2(msg, desired_encoding="bgr8")
        results = self.model(color_img, imgsz=self.imgsz, conf=self.conf,
                             classes=[TARGET_CLASS_ID], verbose=False)
        annotated = results[0].plot()

        # FPS 계산 — 프레임 처리 시각을 deque에 누적 후 최근 N개 평균
        now = time.perf_counter()
        self.frame_times.append(now)
        if len(self.frame_times) >= 2:
            elapsed = self.frame_times[-1] - self.frame_times[0]
            fps = (len(self.frame_times) - 1) / elapsed if elapsed > 0 else 0.0
        else:
            fps = 0.0
        infer_ms = (now - t_start) * 1000.0  # 이번 프레임 추론+처리 시간

        n_det = len(results[0].boxes)
        self.get_logger().info(
            f"FPS: {fps:5.1f}  {infer_ms:5.1f}ms  | {n_det} {TARGET_LABEL}"
            + ("s" if n_det != 1 else "")
        )

        for box in results[0].boxes:
            x1, y1, x2, y2 = box.xyxy[0].cpu().numpy().astype(int)
            cx, cy = (x1 + x2) // 2, (y1 + y2) // 2

            z, stats = sample_depth(self.latest_depth, x1, y1, x2, y2,
                                    percentile=self.depth_percentile,
                                    debug=self.debug_depth)
            xyz = deproject(cx, cy, z, **self.intrinsics) if z > 0 else (0.0, 0.0, 0.0)

            draw_3d_label(annotated, cx, cy, xyz)

            if z > 0:
                self.get_logger().info(
                    f"  └ {TARGET_LABEL}  ({xyz[0]:+.3f}, {xyz[1]:+.3f}, {xyz[2]:.3f}) m"
                )
                if stats and stats["valid"] > 0:
                    self.get_logger().info(
                        f"     stats: valid={stats['valid']}/{stats['total']} "
                        f"min={stats['min']:.2f} p10={stats['p10']:.2f} "
                        f"p25={stats['p25']:.2f} p50={stats['p50']:.2f} "
                        f"p75={stats['p75']:.2f} max={stats['max']:.2f}"
                    )

        cv2.putText(annotated, f"FPS: {fps:.1f}  ({infer_ms:.0f}ms/frame)",
                    (10, 30), cv2.FONT_HERSHEY_SIMPLEX, 0.8, (0, 255, 0), 2)

        if self.show_depth:
            depth_colormap = cv2.applyColorMap(
                cv2.convertScaleAbs(self.latest_depth, alpha=0.03), cv2.COLORMAP_JET
            )
            display = np.hstack([annotated, depth_colormap])
        else:
            display = annotated

        if not self.no_display:
            if self.display_scale != 1.0:
                h, w = display.shape[:2]
                display = cv2.resize(display, (int(w * self.display_scale),
                                               int(h * self.display_scale)))
            cv2.imshow(f"{TARGET_LABEL} 3D | RealSense", display)
            key = cv2.waitKey(1) & 0xFF
            if key == ord("q"):
                rclpy.shutdown()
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
    parser.add_argument("--depth-percentile", type=int, default=25)
    parser.add_argument("--debug-depth", action="store_true")
    args, ros_args = parser.parse_known_args()

    rclpy.init(args=ros_args or None)
    try:
        node = Object3DDetector(args.model, args.conf,
                                args.imgsz, args.device, args.no_display,
                                args.display_scale, args.depth_percentile,
                                args.debug_depth)
    except Exception as e:
        print(f"[object_3d_detector] 시작 실패: {e}", file=sys.stderr)
        rclpy.shutdown()
        return 1

    rclpy.spin(node)
    node.destroy_node()
    cv2.destroyAllWindows()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
