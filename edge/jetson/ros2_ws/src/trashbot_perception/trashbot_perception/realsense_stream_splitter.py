#!/usr/bin/env python3
"""
RealSense RGB-D stream splitter for VSLAM and detection.

One RealSense driver owns the camera. This node relays the original high-detail
stream for YOLO detection and publishes a resized stream for RTAB-Map/VSLAM.
"""

from __future__ import annotations

from dataclasses import dataclass
from typing import Optional

import cv2
import rclpy
from cv_bridge import CvBridge, CvBridgeError
from rclpy.node import Node
from rclpy.qos import DurabilityPolicy, QoSProfile, ReliabilityPolicy, qos_profile_sensor_data
from sensor_msgs.msg import CameraInfo, Image


@dataclass(frozen=True)
class ResizeTarget:
    width: int
    height: int

    @classmethod
    def from_params(cls, width: int, height: int) -> "ResizeTarget":
        if width <= 0 or height <= 0:
            raise ValueError("vslam_width and vslam_height must be positive")
        return cls(width=width, height=height)


class RealSenseStreamSplitter(Node):
    def __init__(self) -> None:
        super().__init__("realsense_stream_splitter")

        self.declare_parameter("input_color_topic", "/camera/camera/color/image_raw")
        self.declare_parameter(
            "input_depth_topic", "/camera/camera/aligned_depth_to_color/image_raw"
        )
        self.declare_parameter("input_camera_info_topic", "/camera/camera/color/camera_info")

        self.declare_parameter("detection_color_topic", "/camera/detection/color/image_raw")
        self.declare_parameter(
            "detection_depth_topic", "/camera/detection/aligned_depth_to_color/image_raw"
        )
        self.declare_parameter("detection_camera_info_topic", "/camera/detection/color/camera_info")

        self.declare_parameter("vslam_color_topic", "/camera/vslam/color/image_raw")
        self.declare_parameter(
            "vslam_depth_topic", "/camera/vslam/aligned_depth_to_color/image_raw"
        )
        self.declare_parameter("vslam_camera_info_topic", "/camera/vslam/color/camera_info")

        self.declare_parameter("vslam_width", 640)
        self.declare_parameter("vslam_height", 480)
        self.declare_parameter("publish_detection_relay", True)
        self.declare_parameter("log_period_sec", 5.0)

        self.input_color_topic = self.get_parameter("input_color_topic").value
        self.input_depth_topic = self.get_parameter("input_depth_topic").value
        self.input_camera_info_topic = self.get_parameter("input_camera_info_topic").value

        self.detection_color_topic = self.get_parameter("detection_color_topic").value
        self.detection_depth_topic = self.get_parameter("detection_depth_topic").value
        self.detection_camera_info_topic = self.get_parameter(
            "detection_camera_info_topic"
        ).value

        self.vslam_color_topic = self.get_parameter("vslam_color_topic").value
        self.vslam_depth_topic = self.get_parameter("vslam_depth_topic").value
        self.vslam_camera_info_topic = self.get_parameter("vslam_camera_info_topic").value

        self.vslam_size = ResizeTarget.from_params(
            int(self.get_parameter("vslam_width").value),
            int(self.get_parameter("vslam_height").value),
        )
        self.publish_detection_relay = bool(
            self.get_parameter("publish_detection_relay").value
        )
        self.log_period_sec = float(self.get_parameter("log_period_sec").value)

        self.bridge = CvBridge()
        self.latest_camera_info: Optional[CameraInfo] = None
        self.color_count = 0
        self.depth_count = 0
        self.camera_info_qos = QoSProfile(
            depth=1,
            reliability=ReliabilityPolicy.RELIABLE,
            durability=DurabilityPolicy.VOLATILE,
        )

        self.vslam_color_pub = self.create_publisher(
            Image, self.vslam_color_topic, qos_profile_sensor_data
        )
        self.vslam_depth_pub = self.create_publisher(
            Image, self.vslam_depth_topic, qos_profile_sensor_data
        )
        self.vslam_info_pub = self.create_publisher(
            CameraInfo, self.vslam_camera_info_topic, self.camera_info_qos
        )

        self.detection_color_pub = None
        self.detection_depth_pub = None
        self.detection_info_pub = None
        if self.publish_detection_relay:
            self.detection_color_pub = self.create_publisher(
                Image, self.detection_color_topic, qos_profile_sensor_data
            )
            self.detection_depth_pub = self.create_publisher(
                Image, self.detection_depth_topic, qos_profile_sensor_data
            )
            self.detection_info_pub = self.create_publisher(
                CameraInfo, self.detection_camera_info_topic, self.camera_info_qos
            )

        self.create_subscription(
            Image, self.input_color_topic, self._on_color, qos_profile_sensor_data
        )
        self.create_subscription(
            Image, self.input_depth_topic, self._on_depth, qos_profile_sensor_data
        )
        self.create_subscription(
            CameraInfo,
            self.input_camera_info_topic,
            self._on_camera_info,
            qos_profile_sensor_data,
        )
        self.create_timer(self.log_period_sec, self._log_status)

        self.get_logger().info(
            "stream splitter 시작: "
            f"input=({self.input_color_topic}, {self.input_depth_topic}) "
            f"detection=({self.detection_color_topic}, {self.detection_depth_topic}) "
            f"vslam=({self.vslam_color_topic}, {self.vslam_depth_topic}) "
            f"vslam_size={self.vslam_size.width}x{self.vslam_size.height} "
            f"detection_relay={self.publish_detection_relay}"
        )

    def _on_camera_info(self, msg: CameraInfo) -> None:
        self.latest_camera_info = msg
        if self.publish_detection_relay and self.detection_info_pub is not None:
            self.detection_info_pub.publish(msg)
        self.vslam_info_pub.publish(self._resize_camera_info(msg, self.vslam_size))

    def _on_color(self, msg: Image) -> None:
        self.color_count += 1
        if self.publish_detection_relay and self.detection_color_pub is not None:
            self.detection_color_pub.publish(msg)

        try:
            resized_msg = self._resize_image_msg(
                msg,
                self.vslam_size,
                interpolation=cv2.INTER_AREA,
            )
        except CvBridgeError as exc:
            self.get_logger().warn(f"color resize 실패: {exc}")
            return
        self.vslam_color_pub.publish(resized_msg)

    def _on_depth(self, msg: Image) -> None:
        self.depth_count += 1
        if self.publish_detection_relay and self.detection_depth_pub is not None:
            self.detection_depth_pub.publish(msg)

        try:
            resized_msg = self._resize_image_msg(
                msg,
                self.vslam_size,
                interpolation=cv2.INTER_NEAREST,
            )
        except CvBridgeError as exc:
            self.get_logger().warn(f"depth resize 실패: {exc}")
            return
        self.vslam_depth_pub.publish(resized_msg)

    def _resize_image_msg(
        self,
        msg: Image,
        target: ResizeTarget,
        interpolation: int,
    ) -> Image:
        cv_img = self.bridge.imgmsg_to_cv2(msg, desired_encoding="passthrough")
        resized = cv2.resize(
            cv_img,
            (target.width, target.height),
            interpolation=interpolation,
        )
        out = self.bridge.cv2_to_imgmsg(resized, encoding=msg.encoding)
        out.header = msg.header
        return out

    @staticmethod
    def _resize_camera_info(msg: CameraInfo, target: ResizeTarget) -> CameraInfo:
        out = CameraInfo()
        out.header = msg.header
        out.height = target.height
        out.width = target.width
        out.distortion_model = msg.distortion_model
        out.d = list(msg.d)
        out.r = list(msg.r)
        out.binning_x = msg.binning_x
        out.binning_y = msg.binning_y
        out.roi = msg.roi

        scale_x = target.width / msg.width if msg.width else 1.0
        scale_y = target.height / msg.height if msg.height else 1.0

        out.k = list(msg.k)
        out.k[0] *= scale_x
        out.k[2] *= scale_x
        out.k[4] *= scale_y
        out.k[5] *= scale_y

        out.p = list(msg.p)
        out.p[0] *= scale_x
        out.p[2] *= scale_x
        out.p[5] *= scale_y
        out.p[6] *= scale_y

        return out

    def _log_status(self) -> None:
        self.get_logger().info(
            "stream splitter status: "
            f"color={self.color_count} depth={self.depth_count} "
            f"camera_info={'ok' if self.latest_camera_info is not None else 'wait'}"
        )


def main(args=None) -> None:
    rclpy.init(args=args)
    node = RealSenseStreamSplitter()
    try:
        rclpy.spin(node)
    except KeyboardInterrupt:
        pass
    finally:
        node.destroy_node()
        rclpy.shutdown()


if __name__ == "__main__":
    main()
