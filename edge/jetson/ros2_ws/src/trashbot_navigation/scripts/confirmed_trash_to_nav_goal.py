#!/usr/bin/env python3
"""Convert confirmed map-frame trash detections into Nav2 goal candidates."""

from __future__ import annotations

import math
import sys
import zlib
from typing import Optional

import rclpy
from geometry_msgs.msg import PoseStamped
from rclpy.duration import Duration
from rclpy.executors import ExternalShutdownException
from rclpy.node import Node
from rclpy.time import Time
from tf2_ros import Buffer, TransformException, TransformListener
from vision_msgs.msg import Detection3D, Detection3DArray
from visualization_msgs.msg import Marker, MarkerArray


def yaw_to_quaternion(yaw: float):
    qz = math.sin(yaw * 0.5)
    qw = math.cos(yaw * 0.5)
    return 0.0, 0.0, qz, qw


def parse_confirmed_detection(det: Detection3D, fallback_id: str) -> tuple[str, str, float]:
    if not det.results:
        return "UNKNOWN_TRASH", fallback_id, 0.0

    hyp = det.results[0].hypothesis
    confidence = float(hyp.score)
    if ":" in hyp.class_id:
        trash_type, trash_id = hyp.class_id.split(":", 1)
        return trash_type or "UNKNOWN_TRASH", trash_id or fallback_id, confidence
    return hyp.class_id or "UNKNOWN_TRASH", fallback_id, confidence


class ConfirmedTrashToNavGoal(Node):
    def __init__(self) -> None:
        super().__init__("confirmed_trash_to_nav_goal")

        self.declare_parameter("input_topic", "/confirmed_trash")
        self.declare_parameter("goal_topic", "/goal_pose")
        self.declare_parameter("candidate_topic", "/trash/nav_goal_candidate")
        self.declare_parameter("marker_topic", "/trash/nav_goal_markers")
        self.declare_parameter("target_frame", "map")
        self.declare_parameter("robot_frame", "base_footprint")
        self.declare_parameter("publish_goal", False)
        self.declare_parameter("one_goal_per_trash", True)
        self.declare_parameter("approach_distance_m", 0.45)
        self.declare_parameter("close_enough_m", 0.35)
        self.declare_parameter("lookup_timeout_s", 0.2)
        self.declare_parameter("marker_scale_m", 0.18)
        self.declare_parameter("republish_period_s", 1.0)

        self.input_topic = self._string_param("input_topic")
        self.goal_topic = self._string_param("goal_topic")
        self.candidate_topic = self._string_param("candidate_topic")
        self.marker_topic = self._string_param("marker_topic")
        self.target_frame = self._string_param("target_frame")
        self.robot_frame = self._string_param("robot_frame")
        self.publish_goal = self._bool_param("publish_goal")
        self.one_goal_per_trash = self._bool_param("one_goal_per_trash")
        self.approach_distance_m = self._float_param("approach_distance_m")
        self.close_enough_m = self._float_param("close_enough_m")
        self.lookup_timeout_s = self._float_param("lookup_timeout_s")
        self.marker_scale_m = self._float_param("marker_scale_m")
        self.republish_period_s = self._float_param("republish_period_s")

        if self.approach_distance_m <= 0.0:
            raise ValueError("approach_distance_m must be greater than 0")
        if self.close_enough_m < 0.0:
            raise ValueError("close_enough_m must be non-negative")

        self.tf_buffer = Buffer()
        self.tf_listener = TransformListener(self.tf_buffer, self)
        self.handled_trash_ids: set[str] = set()
        self.last_candidate: Optional[PoseStamped] = None
        self.active_markers: dict[tuple[str, int], Marker] = {}

        self.goal_pub = self.create_publisher(PoseStamped, self.goal_topic, 10)
        self.candidate_pub = self.create_publisher(PoseStamped, self.candidate_topic, 10)
        self.marker_pub = self.create_publisher(MarkerArray, self.marker_topic, 10)
        self.sub = self.create_subscription(
            Detection3DArray, self.input_topic, self._on_confirmed_trash, 10
        )
        self.republish_timer = None
        if self.republish_period_s > 0.0:
            self.republish_timer = self.create_timer(
                self.republish_period_s, self._republish_last_candidate
            )

        mode = "publish /goal_pose" if self.publish_goal else "candidate-only"
        self.get_logger().info(
            "confirmed trash goal bridge started: "
            f"{self.input_topic} -> {self.candidate_topic} ({mode}), "
            f"target_frame={self.target_frame}, robot_frame={self.robot_frame}, "
            f"approach_distance={self.approach_distance_m:.2f}m, "
            f"republish_period={self.republish_period_s:.2f}s"
        )

    def _string_param(self, name: str) -> str:
        return self.get_parameter(name).get_parameter_value().string_value

    def _bool_param(self, name: str) -> bool:
        return self.get_parameter(name).get_parameter_value().bool_value

    def _float_param(self, name: str) -> float:
        return self.get_parameter(name).get_parameter_value().double_value

    def _on_confirmed_trash(self, msg: Detection3DArray) -> None:
        if not msg.detections:
            return

        if msg.header.frame_id != self.target_frame:
            self.get_logger().warn(
                f"ignore confirmed trash in frame '{msg.header.frame_id}', "
                f"expected '{self.target_frame}'"
            )
            return

        robot_pose = self._lookup_robot_pose()
        if robot_pose is None:
            return

        for index, det in enumerate(msg.detections):
            fallback_id = self._fallback_id(det, index)
            trash_type, trash_id, confidence = parse_confirmed_detection(det, fallback_id)
            if self.one_goal_per_trash and trash_id in self.handled_trash_ids:
                continue

            trash_x = float(det.bbox.center.position.x)
            trash_y = float(det.bbox.center.position.y)
            goal = self._make_goal_pose(robot_pose, trash_x, trash_y)
            if goal is None:
                self.get_logger().info(
                    f"trash already close enough: id={trash_id} type={trash_type} "
                    f"trash=({trash_x:.3f}, {trash_y:.3f})"
                )
                self.handled_trash_ids.add(trash_id)
                continue

            markers = self._make_markers(goal, trash_x, trash_y, trash_id, trash_type)
            self._publish_candidate(goal, markers)
            if self.publish_goal:
                self.goal_pub.publish(goal)

            self.handled_trash_ids.add(trash_id)
            self.get_logger().info(
                f"trash goal {'published' if self.publish_goal else 'candidate'}: "
                f"id={trash_id} type={trash_type} conf={confidence:.3f} "
                f"trash=({trash_x:.3f}, {trash_y:.3f}) "
                f"goal=({goal.pose.position.x:.3f}, {goal.pose.position.y:.3f})"
            )

    def _lookup_robot_pose(self) -> Optional[PoseStamped]:
        try:
            transform = self.tf_buffer.lookup_transform(
                self.target_frame,
                self.robot_frame,
                Time(),
                timeout=Duration(seconds=self.lookup_timeout_s),
            )
        except TransformException as exc:
            self.get_logger().warn(
                f"waiting for TF {self.target_frame} <- {self.robot_frame}: {exc}",
                throttle_duration_sec=2.0,
            )
            return None

        pose = PoseStamped()
        pose.header = transform.header
        pose.pose.position.x = transform.transform.translation.x
        pose.pose.position.y = transform.transform.translation.y
        pose.pose.position.z = transform.transform.translation.z
        pose.pose.orientation = transform.transform.rotation
        return pose

    def _make_goal_pose(
        self, robot_pose: PoseStamped, trash_x: float, trash_y: float
    ) -> Optional[PoseStamped]:
        robot_x = float(robot_pose.pose.position.x)
        robot_y = float(robot_pose.pose.position.y)
        dx = robot_x - trash_x
        dy = robot_y - trash_y
        distance = math.hypot(dx, dy)

        if distance <= max(self.close_enough_m, self.approach_distance_m):
            return None

        if distance < 1e-6:
            direction_x, direction_y = -1.0, 0.0
        else:
            direction_x, direction_y = dx / distance, dy / distance

        goal_x = trash_x + direction_x * self.approach_distance_m
        goal_y = trash_y + direction_y * self.approach_distance_m
        yaw = math.atan2(trash_y - goal_y, trash_x - goal_x)
        qx, qy, qz, qw = yaw_to_quaternion(yaw)

        goal = PoseStamped()
        goal.header.stamp = self.get_clock().now().to_msg()
        goal.header.frame_id = self.target_frame
        goal.pose.position.x = goal_x
        goal.pose.position.y = goal_y
        goal.pose.position.z = 0.0
        goal.pose.orientation.x = qx
        goal.pose.orientation.y = qy
        goal.pose.orientation.z = qz
        goal.pose.orientation.w = qw
        return goal

    def _publish_candidate(self, goal: PoseStamped, markers: MarkerArray) -> None:
        stamp = self.get_clock().now().to_msg()
        goal.header.stamp = stamp
        for marker in markers.markers:
            marker.header.stamp = stamp
            self.active_markers[(marker.ns, marker.id)] = marker

        self.last_candidate = goal
        self.candidate_pub.publish(goal)
        self.marker_pub.publish(MarkerArray(markers=list(self.active_markers.values())))

    def _republish_last_candidate(self) -> None:
        if self.last_candidate is None and not self.active_markers:
            return

        stamp = self.get_clock().now().to_msg()
        if self.last_candidate is not None:
            self.last_candidate.header.stamp = stamp
            self.candidate_pub.publish(self.last_candidate)

        markers = list(self.active_markers.values())
        for marker in markers:
            marker.header.stamp = stamp
        self.marker_pub.publish(MarkerArray(markers=markers))

    @staticmethod
    def _fallback_id(det: Detection3D, index: int) -> str:
        p = det.bbox.center.position
        return f"trash_{index}_{p.x:.2f}_{p.y:.2f}_{p.z:.2f}"

    def _make_markers(
        self,
        goal: PoseStamped,
        trash_x: float,
        trash_y: float,
        trash_id: str,
        trash_type: str,
    ) -> MarkerArray:
        stamp = goal.header.stamp
        marker_id_base = zlib.crc32(trash_id.encode("utf-8")) % 100000

        trash_marker = Marker()
        trash_marker.header.stamp = stamp
        trash_marker.header.frame_id = self.target_frame
        trash_marker.ns = "confirmed_trash"
        trash_marker.id = marker_id_base
        trash_marker.type = Marker.SPHERE
        trash_marker.action = Marker.ADD
        trash_marker.pose.position.x = trash_x
        trash_marker.pose.position.y = trash_y
        trash_marker.pose.position.z = 0.05
        trash_marker.pose.orientation.w = 1.0
        trash_marker.scale.x = self.marker_scale_m
        trash_marker.scale.y = self.marker_scale_m
        trash_marker.scale.z = self.marker_scale_m
        trash_marker.color.r = 1.0
        trash_marker.color.g = 0.25
        trash_marker.color.b = 0.0
        trash_marker.color.a = 0.9

        goal_marker = Marker()
        goal_marker.header = goal.header
        goal_marker.ns = "trash_nav_goal"
        goal_marker.id = marker_id_base + 1
        goal_marker.type = Marker.ARROW
        goal_marker.action = Marker.ADD
        goal_marker.pose = goal.pose
        goal_marker.scale.x = self.marker_scale_m * 1.8
        goal_marker.scale.y = self.marker_scale_m * 0.45
        goal_marker.scale.z = self.marker_scale_m * 0.45
        goal_marker.color.r = 0.0
        goal_marker.color.g = 0.6
        goal_marker.color.b = 1.0
        goal_marker.color.a = 0.9

        label_marker = Marker()
        label_marker.header = goal.header
        label_marker.ns = "trash_nav_goal_label"
        label_marker.id = marker_id_base + 2
        label_marker.type = Marker.TEXT_VIEW_FACING
        label_marker.action = Marker.ADD
        label_marker.pose.position.x = trash_x
        label_marker.pose.position.y = trash_y
        label_marker.pose.position.z = 0.35
        label_marker.pose.orientation.w = 1.0
        label_marker.scale.z = 0.18
        label_marker.color.r = 1.0
        label_marker.color.g = 1.0
        label_marker.color.b = 1.0
        label_marker.color.a = 0.95
        label_marker.text = f"{trash_type} {trash_id}"

        return MarkerArray(markers=[trash_marker, goal_marker, label_marker])


def main() -> int:
    rclpy.init()
    try:
        node = ConfirmedTrashToNavGoal()
    except Exception as exc:
        print(f"[confirmed_trash_to_nav_goal] startup failed: {exc}", file=sys.stderr)
        rclpy.try_shutdown()
        return 1

    try:
        rclpy.spin(node)
    except (KeyboardInterrupt, ExternalShutdownException):
        pass
    finally:
        node.destroy_node()
        rclpy.try_shutdown()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
