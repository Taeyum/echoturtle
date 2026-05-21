#!/usr/bin/env python3

import os
import sys
import threading
from datetime import datetime
from typing import List, Optional

import cv2
import numpy as np
import rclpy
from cv_bridge import CvBridge
from rclpy.node import Node
from rclpy.qos import qos_profile_sensor_data
from sensor_msgs.msg import Image


SAVE_DIR = os.path.join(os.path.dirname(__file__), "captures")

COLOR_TOPIC = "/camera/camera/color/image_raw"
DEPTH_TOPIC = "/camera/camera/depth/image_rect_raw"


class RealsenseImageSaver(Node):
    def __init__(self) -> None:
        super().__init__("realsense_image_saver")

        os.makedirs(SAVE_DIR, exist_ok=True)

        self.bridge = CvBridge()
        self.latest_color: Optional[np.ndarray] = None
        self.latest_depth: Optional[np.ndarray] = None

        self.create_subscription(
            Image,
            COLOR_TOPIC,
            self._color_callback,
            qos_profile_sensor_data,
        )
        self.create_subscription(
            Image,
            DEPTH_TOPIC,
            self._depth_callback,
            qos_profile_sensor_data,
        )

        self.get_logger().info(f"저장 경로: {SAVE_DIR}")
        self.get_logger().info("Enter: 이미지 저장 / q + Enter: 종료")

        input_thread = threading.Thread(target=self._input_loop, daemon=True)
        input_thread.start()

    def _color_callback(self, msg: Image) -> None:
        self.latest_color = self.bridge.imgmsg_to_cv2(msg, desired_encoding="bgr8")

    def _depth_callback(self, msg: Image) -> None:
        # passthrough 로 받으면 16bit 원본 mm 값 보존
        self.latest_depth = self.bridge.imgmsg_to_cv2(msg, desired_encoding="passthrough")

    def _save(self) -> None:
        if self.latest_color is None or self.latest_depth is None:
            self.get_logger().warn("아직 이미지를 받지 못했습니다. 잠시 후 다시 시도하세요.")
            return

        ts = datetime.now().strftime("%Y%m%d_%H%M%S")

        color_path = f"{SAVE_DIR}/color_{ts}.png"
        depth_path = f"{SAVE_DIR}/depth_{ts}.png"       # 16bit 원본 mm값
        depth_vis_path = f"{SAVE_DIR}/depth_vis_{ts}.png"  # 시각화용 컬러맵

        cv2.imwrite(color_path, self.latest_color)
        cv2.imwrite(depth_path, self.latest_depth)

        depth_colormap = cv2.applyColorMap(
            cv2.convertScaleAbs(self.latest_depth, alpha=0.03),
            cv2.COLORMAP_JET,
        )
        cv2.imwrite(depth_vis_path, depth_colormap)

        h, w = self.latest_depth.shape
        center_dist_mm = int(self.latest_depth[h // 2, w // 2])

        self.get_logger().info(f"저장: {color_path}")
        self.get_logger().info(
            f"화면 중앙까지 거리: {center_dist_mm}mm ({center_dist_mm / 1000:.2f}m)"
        )

    def _input_loop(self) -> None:
        while True:
            try:
                key = input()
            except EOFError:
                break

            if key.strip().lower() == "q":
                self.get_logger().info("종료합니다.")
                rclpy.shutdown()
                break
            else:
                self._save()


def main(argv: List[str] | None = None) -> int:
    rclpy.init(args=argv)
    try:
        node = RealsenseImageSaver()
    except Exception as exc:
        print(f"[realsense_image_saver] 시작 실패: {exc}", file=sys.stderr)
        rclpy.shutdown()
        return 1

    rclpy.spin(node)
    node.destroy_node()
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
