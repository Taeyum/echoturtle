#!/usr/bin/env python3

import math

import rclpy
from geometry_msgs.msg import PointStamped
from rclpy.executors import ExternalShutdownException
from rclpy.node import Node
from rclpy.time import Time
from tf2_ros import Buffer, TransformException, TransformListener
from visualization_msgs.msg import Marker


def _rotate_vector_by_quaternion(vector, quaternion):
    x, y, z = vector
    qx, qy, qz, qw = quaternion

    norm = math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw)
    if norm == 0.0:
        return x, y, z

    qx /= norm
    qy /= norm
    qz /= norm
    qw /= norm

    # Optimized q * v * q^-1 rotation.
    tx = 2.0 * (qy * z - qz * y)
    ty = 2.0 * (qz * x - qx * z)
    tz = 2.0 * (qx * y - qy * x)

    rx = x + qw * tx + (qy * tz - qz * ty)
    ry = y + qw * ty + (qz * tx - qx * tz)
    rz = z + qw * tz + (qx * ty - qy * tx)
    return rx, ry, rz


class TrashPoseProjectorMock(Node):
    """Publish a mock trash point in camera frame and project it into map frame."""

    def __init__(self):
        super().__init__("trash_pose_projector_mock")

        self.declare_parameter("camera_frame", "camera_color_optical_frame")
        self.declare_parameter("target_frame", "map")
        self.declare_parameter("mock_forward_m", 1.2)
        self.declare_parameter("mock_right_m", 0.0)
        self.declare_parameter("mock_down_m", 0.0)
        self.declare_parameter("project_to_floor", True)
        self.declare_parameter("floor_z_m", 0.0)
        self.declare_parameter("lock_first_detection", False)
        self.declare_parameter("publish_rate_hz", 1.0)
        self.declare_parameter("marker_scale_m", 0.18)
        self.declare_parameter("marker_namespace", "trash_mock")
        self.declare_parameter("locked_marker_namespace", "trash_locked_mock")
        self.declare_parameter("marker_id", 1)
        self.declare_parameter("marker_r", 1.0)
        self.declare_parameter("marker_g", 0.2)
        self.declare_parameter("marker_b", 0.0)
        self.declare_parameter("marker_a", 0.95)
        self.declare_parameter("locked_marker_r", 0.0)
        self.declare_parameter("locked_marker_g", 0.8)
        self.declare_parameter("locked_marker_b", 1.0)
        self.declare_parameter("locked_marker_a", 0.95)

        self.camera_frame = self.get_parameter("camera_frame").value
        self.target_frame = self.get_parameter("target_frame").value
        self.mock_forward_m = float(self.get_parameter("mock_forward_m").value)
        self.mock_right_m = float(self.get_parameter("mock_right_m").value)
        self.mock_down_m = float(self.get_parameter("mock_down_m").value)
        self.project_to_floor = bool(self.get_parameter("project_to_floor").value)
        self.floor_z_m = float(self.get_parameter("floor_z_m").value)
        self.lock_first_detection = bool(
            self.get_parameter("lock_first_detection").value
        )
        self.publish_rate_hz = float(self.get_parameter("publish_rate_hz").value)
        self.marker_scale_m = float(self.get_parameter("marker_scale_m").value)
        self.marker_namespace = self.get_parameter("marker_namespace").value
        self.locked_marker_namespace = self.get_parameter(
            "locked_marker_namespace"
        ).value
        self.marker_id = int(self.get_parameter("marker_id").value)
        self.marker_r = float(self.get_parameter("marker_r").value)
        self.marker_g = float(self.get_parameter("marker_g").value)
        self.marker_b = float(self.get_parameter("marker_b").value)
        self.marker_a = float(self.get_parameter("marker_a").value)
        self.locked_marker_r = float(self.get_parameter("locked_marker_r").value)
        self.locked_marker_g = float(self.get_parameter("locked_marker_g").value)
        self.locked_marker_b = float(self.get_parameter("locked_marker_b").value)
        self.locked_marker_a = float(self.get_parameter("locked_marker_a").value)
        self.locked_map_point = None

        if self.publish_rate_hz <= 0.0:
            raise ValueError("publish_rate_hz must be greater than 0")

        self.tf_buffer = Buffer()
        self.tf_listener = TransformListener(self.tf_buffer, self)

        self.camera_point_pub = self.create_publisher(
            PointStamped, "/trash/mock_point_camera", 10
        )
        self.map_point_pub = self.create_publisher(PointStamped, "/trash/map_point", 10)
        self.marker_pub = self.create_publisher(Marker, "/trash/markers", 10)
        self.locked_point_pub = self.create_publisher(
            PointStamped, "/trash/locked_point", 10
        )
        self.locked_marker_pub = self.create_publisher(
            Marker, "/trash/locked_markers", 10
        )

        self.timer = self.create_timer(1.0 / self.publish_rate_hz, self._on_timer)

        self.get_logger().info(
            "Mock trash projector started: "
            f"{self.camera_frame} -> {self.target_frame}, "
            f"right={self.mock_right_m:.3f} m, "
            f"down={self.mock_down_m:.3f} m, "
            f"forward={self.mock_forward_m:.3f} m, "
            f"lock_first_detection={self.lock_first_detection}"
        )

    def _on_timer(self):
        stamp = self.get_clock().now().to_msg()

        camera_point = PointStamped()
        camera_point.header.stamp = stamp
        camera_point.header.frame_id = self.camera_frame
        camera_point.point.x = self.mock_right_m
        camera_point.point.y = self.mock_down_m
        camera_point.point.z = self.mock_forward_m
        self.camera_point_pub.publish(camera_point)

        try:
            transform = self.tf_buffer.lookup_transform(
                self.target_frame, self.camera_frame, Time()
            )
        except TransformException as exc:
            self.get_logger().warn(
                f"Waiting for TF {self.target_frame} <- {self.camera_frame}: {exc}",
                throttle_duration_sec=2.0,
            )
            return

        map_point = self._transform_point(camera_point, transform)
        if self.project_to_floor:
            map_point.point.z = self.floor_z_m

        map_point.header.stamp = stamp
        self.map_point_pub.publish(map_point)
        self.marker_pub.publish(
            self._make_marker(
                map_point,
                namespace=self.marker_namespace,
                marker_id=self.marker_id,
                color=(self.marker_r, self.marker_g, self.marker_b, self.marker_a),
            )
        )

        if self.lock_first_detection:
            if self.locked_map_point is None:
                self.locked_map_point = self._copy_point_stamped(map_point)
                self.get_logger().info(
                    "Locked first mock trash point in map frame: "
                    f"x={self.locked_map_point.point.x:.3f}, "
                    f"y={self.locked_map_point.point.y:.3f}, "
                    f"z={self.locked_map_point.point.z:.3f}"
                )

            locked_point = self._copy_point_stamped(self.locked_map_point)
            locked_point.header.stamp = stamp
            self.locked_point_pub.publish(locked_point)
            self.locked_marker_pub.publish(
                self._make_marker(
                    locked_point,
                    namespace=self.locked_marker_namespace,
                    marker_id=self.marker_id,
                    color=(
                        self.locked_marker_r,
                        self.locked_marker_g,
                        self.locked_marker_b,
                        self.locked_marker_a,
                    ),
                )
            )

    def _transform_point(self, point_msg, transform):
        translation = transform.transform.translation
        rotation = transform.transform.rotation

        rotated_x, rotated_y, rotated_z = _rotate_vector_by_quaternion(
            (point_msg.point.x, point_msg.point.y, point_msg.point.z),
            (rotation.x, rotation.y, rotation.z, rotation.w),
        )

        transformed = PointStamped()
        transformed.header.frame_id = self.target_frame
        transformed.header.stamp = transform.header.stamp
        transformed.point.x = rotated_x + translation.x
        transformed.point.y = rotated_y + translation.y
        transformed.point.z = rotated_z + translation.z
        return transformed

    def _copy_point_stamped(self, point_msg):
        copied = PointStamped()
        copied.header.frame_id = point_msg.header.frame_id
        copied.header.stamp = point_msg.header.stamp
        copied.point.x = point_msg.point.x
        copied.point.y = point_msg.point.y
        copied.point.z = point_msg.point.z
        return copied

    def _make_marker(self, map_point, namespace, marker_id, color):
        red, green, blue, alpha = color

        marker = Marker()
        marker.header = map_point.header
        marker.ns = namespace
        marker.id = marker_id
        marker.type = Marker.SPHERE
        marker.action = Marker.ADD
        marker.pose.position.x = map_point.point.x
        marker.pose.position.y = map_point.point.y
        marker.pose.position.z = map_point.point.z
        marker.pose.orientation.w = 1.0
        marker.scale.x = self.marker_scale_m
        marker.scale.y = self.marker_scale_m
        marker.scale.z = self.marker_scale_m
        marker.color.r = red
        marker.color.g = green
        marker.color.b = blue
        marker.color.a = alpha
        return marker


def main(args=None):
    rclpy.init(args=args)
    node = TrashPoseProjectorMock()
    try:
        rclpy.spin(node)
    except (KeyboardInterrupt, ExternalShutdownException):
        pass
    finally:
        node.destroy_node()
        if rclpy.ok():
            rclpy.shutdown()


if __name__ == "__main__":
    main()
