#!/usr/bin/env python3
"""Visualize a push-to-bin path for Duri in map coordinates."""

from __future__ import annotations

import math
from dataclasses import dataclass
from typing import Optional

import rclpy
from geometry_msgs.msg import Point, PoseStamped
from nav_msgs.msg import Path
from rclpy.duration import Duration
from rclpy.executors import ExternalShutdownException
from rclpy.node import Node
from rclpy.time import Time
from tf2_ros import Buffer, TransformException, TransformListener
from visualization_msgs.msg import Marker, MarkerArray


@dataclass(frozen=True)
class XY:
    x: float
    y: float

    def distance_to(self, other: "XY") -> float:
        return math.hypot(self.x - other.x, self.y - other.y)

    def shifted(self, direction: "XY", distance: float) -> "XY":
        return XY(self.x + direction.x * distance, self.y + direction.y * distance)


@dataclass(frozen=True)
class Pose2D:
    xy: XY
    yaw: float

    @property
    def forward(self) -> XY:
        return XY(math.cos(self.yaw), math.sin(self.yaw))


def yaw_to_quaternion(yaw: float) -> tuple[float, float, float, float]:
    return 0.0, 0.0, math.sin(yaw * 0.5), math.cos(yaw * 0.5)


def quaternion_to_yaw(x: float, y: float, z: float, w: float) -> float:
    return math.atan2(2.0 * (w * z + x * y), 1.0 - 2.0 * (y * y + z * z))


def normalize(dx: float, dy: float) -> XY:
    norm = math.hypot(dx, dy)
    if norm < 1e-6:
        raise ValueError("trash and bin positions are too close to define push direction")
    return XY(dx / norm, dy / norm)


def make_point(xy: XY, z: float = 0.02) -> Point:
    point = Point()
    point.x = xy.x
    point.y = xy.y
    point.z = z
    return point


class TrashPushPathVisualizer(Node):
    def __init__(self) -> None:
        super().__init__("trash_push_path_visualizer")

        self.declare_parameter("frame_id", "map")
        self.declare_parameter("robot_frame", "base_footprint")
        self.declare_parameter("path_topic", "/trash_push/push_path")
        self.declare_parameter("approach_pose_topic", "/trash_push/approach_pose")
        self.declare_parameter("marker_topic", "/trash_push/markers")
        self.declare_parameter("trash_x", 0.0)
        self.declare_parameter("trash_y", 0.0)
        self.declare_parameter("bin_x", 1.5)
        self.declare_parameter("bin_y", 0.0)
        self.declare_parameter("bin_target_x", 1.5)
        self.declare_parameter("bin_target_y", 0.0)
        self.declare_parameter("robot_x", -1.0)
        self.declare_parameter("robot_y", -1.0)
        self.declare_parameter("robot_yaw_deg", 0.0)
        self.declare_parameter("trash_contact_smooth_m", 0.70)
        self.declare_parameter("contact_tangent_mode", "robot_to_drop")
        self.declare_parameter("side_clearance_m", 0.60)
        self.declare_parameter("bin_curve_lateral_m", 0.35)
        self.declare_parameter("bin_curve_side", "auto")
        self.declare_parameter("bin_entry_yaw_deg", 999.0)
        self.declare_parameter("bin_entry_offset_m", 0.55)
        self.declare_parameter("robot_radius_m", 0.45)
        self.declare_parameter("detour_side", "auto")
        self.declare_parameter("approach_mode", "curve")
        self.declare_parameter("curve_samples", 24)
        self.declare_parameter("use_robot_tf_start", True)
        self.declare_parameter("lookup_timeout_s", 0.2)
        self.declare_parameter("publish_period_s", 1.0)
        self.declare_parameter("show_candidate_paths", True)

        self.frame_id = self._string_param("frame_id")
        self.robot_frame = self._string_param("robot_frame")
        self.path_topic = self._string_param("path_topic")
        self.approach_pose_topic = self._string_param("approach_pose_topic")
        self.marker_topic = self._string_param("marker_topic")
        self.use_robot_tf_start = self._bool_param("use_robot_tf_start")
        self.lookup_timeout_s = self._float_param("lookup_timeout_s")
        self.publish_period_s = self._float_param("publish_period_s")
        self.show_candidate_paths = self._bool_param("show_candidate_paths")

        self.path_pub = self.create_publisher(Path, self.path_topic, 10)
        self.approach_pub = self.create_publisher(PoseStamped, self.approach_pose_topic, 10)
        self.marker_pub = self.create_publisher(MarkerArray, self.marker_topic, 10)

        self.tf_buffer = Buffer()
        self.tf_listener = TransformListener(self.tf_buffer, self)

        if self.publish_period_s <= 0.0:
            raise ValueError("publish_period_s must be greater than 0")
        self.timer = self.create_timer(self.publish_period_s, self._publish_visualization)

        self.get_logger().info(
            "trash push path visualizer started: "
            f"path={self.path_topic}, approach={self.approach_pose_topic}, "
            f"markers={self.marker_topic}, frame={self.frame_id}"
        )

    def _string_param(self, name: str) -> str:
        return self.get_parameter(name).get_parameter_value().string_value

    def _bool_param(self, name: str) -> bool:
        return self.get_parameter(name).get_parameter_value().bool_value

    def _float_param(self, name: str) -> float:
        return self.get_parameter(name).get_parameter_value().double_value

    def _int_param(self, name: str) -> int:
        return self.get_parameter(name).get_parameter_value().integer_value

    def _publish_visualization(self) -> None:
        try:
            plan = self._compute_plan()
        except ValueError as exc:
            self.get_logger().warn(str(exc), throttle_duration_sec=2.0)
            return

        stamp = self.get_clock().now().to_msg()
        self.path_pub.publish(self._make_path(plan["selected_path_points"], stamp))
        self.approach_pub.publish(self._make_pose(plan["trash"], plan["contact_yaw"], stamp))
        self.marker_pub.publish(self._make_markers(plan, stamp))

    def _compute_plan(self) -> dict[str, object]:
        trash = XY(self._float_param("trash_x"), self._float_param("trash_y"))
        bin_xy = XY(self._float_param("bin_x"), self._float_param("bin_y"))
        bin_target = XY(
            self._float_param("bin_target_x"), self._float_param("bin_target_y")
        )
        side_clearance = self._float_param("side_clearance_m")
        trash_contact_smooth = self._float_param("trash_contact_smooth_m")
        contact_tangent_mode = self._string_param("contact_tangent_mode").strip().lower()
        bin_entry_yaw_deg = self._float_param("bin_entry_yaw_deg")
        bin_entry_offset = self._float_param("bin_entry_offset_m")
        robot_radius = self._float_param("robot_radius_m")
        detour_side = self._string_param("detour_side").strip().lower()
        approach_mode = self._string_param("approach_mode").strip().lower()
        curve_samples = self._int_param("curve_samples")

        if side_clearance < 0.0:
            raise ValueError("side_clearance_m must be non-negative")
        if trash_contact_smooth <= 0.0:
            raise ValueError("trash_contact_smooth_m must be greater than 0")
        if contact_tangent_mode not in ("robot_to_drop", "trash_to_drop"):
            raise ValueError(
                "contact_tangent_mode must be 'robot_to_drop' or 'trash_to_drop'"
            )
        if bin_entry_offset < 0.0:
            raise ValueError("bin_entry_offset_m must be non-negative")
        if robot_radius <= 0.0:
            raise ValueError("robot_radius_m must be greater than 0")
        if approach_mode not in ("curve", "polyline"):
            raise ValueError("approach_mode must be 'curve' or 'polyline'")
        if curve_samples < 4:
            raise ValueError("curve_samples must be at least 4")

        entry_dir = self._entry_direction(trash, bin_target, bin_entry_yaw_deg)
        bin_entry_point = bin_target.shifted(entry_dir, -bin_entry_offset)
        push_dir = self._safe_direction(trash, bin_target, entry_dir)
        left_dir = XY(-push_dir.y, push_dir.x)
        right_dir = XY(push_dir.y, -push_dir.x)
        push_yaw = math.atan2(push_dir.y, push_dir.x)

        robot_pose = (
            self._lookup_robot_pose() if self.use_robot_tf_start else self._manual_robot_pose()
        )
        robot_xy = robot_pose.xy if robot_pose is not None else None
        contact_dir = self._contact_direction(
            robot_pose, bin_entry_point, push_dir, contact_tangent_mode
        )
        contact_yaw = math.atan2(contact_dir.y, contact_dir.x)
        left_points = self._candidate_points(
            robot_xy, trash, bin_entry_point, left_dir, side_clearance
        )
        right_points = self._candidate_points(
            robot_xy, trash, bin_entry_point, right_dir, side_clearance
        )
        selected_side = self._select_side(detour_side, robot_xy, left_points, right_points)
        fallback_points = left_points if selected_side == "left" else right_points
        selected_path_points = self._selected_path_points(
            robot_pose,
            trash,
            bin_entry_point,
            contact_dir,
            entry_dir,
            trash_contact_smooth,
            approach_mode,
            curve_samples,
            fallback_points,
        )

        return {
            "trash": trash,
            "bin": bin_xy,
            "bin_target": bin_target,
            "bin_entry_point": bin_entry_point,
            "push_dir": push_dir,
            "contact_dir": contact_dir,
            "entry_dir": entry_dir,
            "push_yaw": push_yaw,
            "contact_yaw": contact_yaw,
            "robot": robot_pose,
            "left_points": left_points,
            "right_points": right_points,
            "selected_side": selected_side,
            "selected_path_points": selected_path_points,
            "robot_radius": robot_radius,
            "trash_contact_smooth": trash_contact_smooth,
        }

    def _manual_robot_pose(self) -> Pose2D:
        return Pose2D(
            XY(self._float_param("robot_x"), self._float_param("robot_y")),
            math.radians(self._float_param("robot_yaw_deg")),
        )

    def _lookup_robot_pose(self) -> Optional[Pose2D]:
        try:
            transform = self.tf_buffer.lookup_transform(
                self.frame_id,
                self.robot_frame,
                Time(),
                timeout=Duration(seconds=self.lookup_timeout_s),
            )
        except TransformException as exc:
            self.get_logger().warn(
                f"waiting for TF {self.frame_id} <- {self.robot_frame}: {exc}",
                throttle_duration_sec=3.0,
            )
            return None

        translation = transform.transform.translation
        rotation = transform.transform.rotation
        return Pose2D(
            XY(float(translation.x), float(translation.y)),
            quaternion_to_yaw(rotation.x, rotation.y, rotation.z, rotation.w),
        )

    @staticmethod
    def _contact_direction(
        robot_pose: Optional[Pose2D],
        drop_reference: XY,
        fallback: XY,
        mode: str,
    ) -> XY:
        if mode == "trash_to_drop" or robot_pose is None:
            return fallback
        if robot_pose.xy.distance_to(drop_reference) < 1e-6:
            return fallback
        return normalize(
            drop_reference.x - robot_pose.xy.x,
            drop_reference.y - robot_pose.xy.y,
        )

    @staticmethod
    def _entry_direction(trash: XY, bin_target: XY, yaw_deg: float) -> XY:
        if abs(yaw_deg) > 360.0:
            return normalize(bin_target.x - trash.x, bin_target.y - trash.y)
        yaw = math.radians(yaw_deg)
        return XY(math.cos(yaw), math.sin(yaw))

    @staticmethod
    def _safe_direction(start: XY, end: XY, fallback: XY) -> XY:
        if start.distance_to(end) < 1e-6:
            return fallback
        return normalize(end.x - start.x, end.y - start.y)

    @staticmethod
    def _candidate_points(
        robot_xy: Optional[XY],
        trash: XY,
        path_goal: XY,
        side_dir: XY,
        side_clearance: float,
    ) -> list[XY]:
        side_entry = trash.shifted(side_dir, side_clearance)
        points = [side_entry, trash, path_goal]
        if robot_xy is not None:
            points.insert(0, robot_xy)
        return points

    @staticmethod
    def _selected_path_points(
        robot_pose: Optional[Pose2D],
        trash: XY,
        path_goal: XY,
        contact_dir: XY,
        entry_dir: XY,
        trash_contact_smooth: float,
        approach_mode: str,
        curve_samples: int,
        fallback_points: list[XY],
    ) -> list[XY]:
        if robot_pose is None or approach_mode == "polyline":
            return fallback_points

        return TrashPushPathVisualizer._single_push_curve_points(
            robot_pose,
            trash,
            path_goal,
            contact_dir,
            entry_dir,
            trash_contact_smooth,
            curve_samples,
        )

    @staticmethod
    def _single_push_curve_points(
        robot_pose: Pose2D,
        trash: XY,
        path_goal: XY,
        contact_dir: XY,
        end_dir: XY,
        contact_smooth: float,
        samples: int,
    ) -> list[XY]:
        start = robot_pose.xy
        end = path_goal
        approach_distance = start.distance_to(trash)
        push_distance = trash.distance_to(end)
        total_distance = approach_distance + push_distance
        if total_distance < 1e-6:
            return [start, end]

        approach_samples = max(4, round(samples * approach_distance / total_distance))
        push_samples = max(4, samples - approach_samples)

        start_handle = TrashPushPathVisualizer._handle_length(
            approach_distance, approach_distance * 0.45
        )
        contact_in_handle = TrashPushPathVisualizer._handle_length(
            approach_distance, contact_smooth
        )
        contact_out_handle = TrashPushPathVisualizer._handle_length(
            push_distance, contact_smooth
        )
        end_handle = TrashPushPathVisualizer._handle_length(
            push_distance, push_distance * 0.45
        )

        approach_controls = [
            start,
            start.shifted(robot_pose.forward, start_handle),
            trash.shifted(contact_dir, -contact_in_handle),
            trash,
        ]
        push_controls = [
            trash,
            trash.shifted(contact_dir, contact_out_handle),
            end.shifted(end_dir, -end_handle),
            end,
        ]

        approach_points = TrashPushPathVisualizer._sample_bezier(
            approach_controls, approach_samples
        )
        push_points = TrashPushPathVisualizer._sample_bezier(
            push_controls, push_samples
        )

        return approach_points[:-1] + push_points

    @staticmethod
    def _handle_length(distance: float, preferred: float) -> float:
        if distance < 1e-6:
            return 0.0
        return min(max(preferred, 0.10), distance * 0.85)

    @staticmethod
    def _sample_bezier(control_points: list[XY], samples: int) -> list[XY]:
        return [
            TrashPushPathVisualizer._de_casteljau(control_points, i / samples)
            for i in range(samples + 1)
        ]

    @staticmethod
    def _de_casteljau(control_points: list[XY], t: float) -> XY:
        points = control_points[:]
        while len(points) > 1:
            points = [
                XY(
                    (1.0 - t) * points[i].x + t * points[i + 1].x,
                    (1.0 - t) * points[i].y + t * points[i + 1].y,
                )
                for i in range(len(points) - 1)
            ]
        return points[0]

    @staticmethod
    def _select_side(
        detour_side: str,
        robot_xy: Optional[XY],
        left_points: list[XY],
        right_points: list[XY],
    ) -> str:
        if detour_side in ("left", "right"):
            return detour_side
        if detour_side != "auto" or robot_xy is None:
            return "left"

        def path_length(points: list[XY]) -> float:
            return sum(points[i].distance_to(points[i + 1]) for i in range(len(points) - 1))

        return "left" if path_length(left_points) <= path_length(right_points) else "right"

    def _make_pose(self, xy: XY, yaw: float, stamp) -> PoseStamped:
        pose = PoseStamped()
        pose.header.stamp = stamp
        pose.header.frame_id = self.frame_id
        pose.pose.position.x = xy.x
        pose.pose.position.y = xy.y
        pose.pose.position.z = 0.0
        qx, qy, qz, qw = yaw_to_quaternion(yaw)
        pose.pose.orientation.x = qx
        pose.pose.orientation.y = qy
        pose.pose.orientation.z = qz
        pose.pose.orientation.w = qw
        return pose

    def _make_path(self, points: list[XY], stamp) -> Path:
        path = Path()
        path.header.stamp = stamp
        path.header.frame_id = self.frame_id
        for index, point in enumerate(points):
            if index < len(points) - 1:
                next_point = points[index + 1]
                yaw = math.atan2(next_point.y - point.y, next_point.x - point.x)
            else:
                prev_point = points[index - 1]
                yaw = math.atan2(point.y - prev_point.y, point.x - prev_point.x)
            path.poses.append(self._make_pose(point, yaw, stamp))
        return path

    def _make_markers(self, plan: dict[str, object], stamp) -> MarkerArray:
        trash: XY = plan["trash"]  # type: ignore[assignment]
        bin_xy: XY = plan["bin"]  # type: ignore[assignment]
        bin_target: XY = plan["bin_target"]  # type: ignore[assignment]
        bin_entry_point: XY = plan["bin_entry_point"]  # type: ignore[assignment]
        push_dir: XY = plan["push_dir"]  # type: ignore[assignment]
        contact_dir: XY = plan["contact_dir"]  # type: ignore[assignment]
        entry_dir: XY = plan["entry_dir"]  # type: ignore[assignment]
        robot_pose: Optional[Pose2D] = plan["robot"]  # type: ignore[assignment]
        left_points: list[XY] = plan["left_points"]  # type: ignore[assignment]
        right_points: list[XY] = plan["right_points"]  # type: ignore[assignment]
        selected_path_points: list[XY] = plan["selected_path_points"]  # type: ignore[assignment]
        selected_side = str(plan["selected_side"])
        robot_radius = float(plan["robot_radius"])

        markers = [self._delete_all_marker(stamp)]
        markers.append(self._sphere_marker(1, "trash", trash, 0.18, (1.0, 0.25, 0.0, 0.95), stamp))
        markers.append(self._cube_marker(2, "bin", bin_xy, 0.35, (0.1, 0.35, 1.0, 0.8), stamp))
        markers.append(self._sphere_marker(4, "bin_target", bin_target, 0.14, (1.0, 0.9, 0.0, 0.95), stamp))
        markers.append(self._sphere_marker(5, "bin_entry_point", bin_entry_point, 0.12, (0.0, 1.0, 1.0, 0.95), stamp))
        markers.append(self._line_marker(10, f"selected_{selected_side}", selected_path_points, 0.045, (0.1, 1.0, 0.1, 0.95), stamp))
        markers.append(self._line_marker(11, "push_segment", [trash, bin_target], 0.07, (1.0, 0.15, 0.0, 0.95), stamp))
        markers.append(
            self._line_marker(
                12,
                "trash_contact_tangent",
                [trash.shifted(contact_dir, -0.45), trash.shifted(contact_dir, 0.45)],
                0.04,
                (1.0, 0.85, 0.0, 0.95),
                stamp,
            )
        )
        markers.append(
            self._line_marker(
                15,
                "bin_entry_normal",
                [bin_entry_point, bin_target],
                0.04,
                (0.0, 1.0, 1.0, 0.95),
                stamp,
            )
        )
        if robot_pose is not None:
            robot_xy = robot_pose.xy
            markers.append(self._sphere_marker(13, "robot_start", robot_xy, 0.16, (0.9, 0.9, 0.9, 0.95), stamp))
            markers.append(self._footprint_marker(14, "start_robot_radius", robot_xy, robot_radius, stamp))
            markers.append(
                self._line_marker(
                    17,
                    "robot_drop_axis",
                    [robot_xy, bin_entry_point],
                    0.025,
                    (0.0, 0.65, 1.0, 0.55),
                    stamp,
                )
            )
            markers.append(
                self._line_marker(
                    16,
                    "robot_heading",
                    [robot_xy, robot_xy.shifted(robot_pose.forward, 0.60)],
                    0.04,
                    (1.0, 1.0, 0.0, 0.95),
                    stamp,
                )
            )
            markers.append(self._text_marker(23, "robot_label", robot_xy, "robot", stamp))
        markers.append(self._text_marker(20, "trash_label", trash, "trash", stamp))
        markers.append(self._text_marker(24, "bin_entry_label", bin_entry_point, "drop", stamp))
        markers.append(self._text_marker(25, "bin_target_label", bin_target, "zone", stamp))

        if self.show_candidate_paths:
            markers.append(self._line_marker(30, "candidate_left", left_points, 0.025, (0.0, 0.8, 1.0, 0.45), stamp))
            markers.append(self._line_marker(31, "candidate_right", right_points, 0.025, (1.0, 0.0, 1.0, 0.45), stamp))
        return MarkerArray(markers=markers)

    def _base_marker(self, marker_id: int, ns: str, marker_type: int, stamp) -> Marker:
        marker = Marker()
        marker.header.stamp = stamp
        marker.header.frame_id = self.frame_id
        marker.ns = ns
        marker.id = marker_id
        marker.type = marker_type
        marker.action = Marker.ADD
        marker.pose.orientation.w = 1.0
        return marker

    def _delete_all_marker(self, stamp) -> Marker:
        marker = self._base_marker(0, "trash_push_reset", Marker.CUBE, stamp)
        marker.action = Marker.DELETEALL
        return marker

    def _sphere_marker(
        self,
        marker_id: int,
        ns: str,
        xy: XY,
        scale: float,
        color: tuple[float, float, float, float],
        stamp,
    ) -> Marker:
        marker = self._base_marker(marker_id, ns, Marker.SPHERE, stamp)
        marker.pose.position = make_point(xy, 0.08)
        marker.scale.x = scale
        marker.scale.y = scale
        marker.scale.z = scale
        marker.color.r, marker.color.g, marker.color.b, marker.color.a = color
        return marker

    def _cube_marker(
        self,
        marker_id: int,
        ns: str,
        xy: XY,
        scale: float,
        color: tuple[float, float, float, float],
        stamp,
    ) -> Marker:
        marker = self._base_marker(marker_id, ns, Marker.CUBE, stamp)
        marker.pose.position = make_point(xy, 0.10)
        marker.scale.x = scale
        marker.scale.y = scale
        marker.scale.z = 0.20
        marker.color.r, marker.color.g, marker.color.b, marker.color.a = color
        return marker

    def _line_marker(
        self,
        marker_id: int,
        ns: str,
        points: list[XY],
        width: float,
        color: tuple[float, float, float, float],
        stamp,
    ) -> Marker:
        marker = self._base_marker(marker_id, ns, Marker.LINE_STRIP, stamp)
        marker.points = [make_point(point, 0.05) for point in points]
        marker.scale.x = width
        marker.color.r, marker.color.g, marker.color.b, marker.color.a = color
        return marker

    def _footprint_marker(self, marker_id: int, ns: str, xy: XY, radius: float, stamp) -> Marker:
        marker = self._base_marker(marker_id, ns, Marker.CYLINDER, stamp)
        marker.pose.position = make_point(xy, 0.01)
        marker.scale.x = radius * 2.0
        marker.scale.y = radius * 2.0
        marker.scale.z = 0.02
        marker.color.r = 1.0
        marker.color.g = 0.85
        marker.color.b = 0.0
        marker.color.a = 0.25
        return marker

    def _text_marker(self, marker_id: int, ns: str, xy: XY, text: str, stamp) -> Marker:
        marker = self._base_marker(marker_id, ns, Marker.TEXT_VIEW_FACING, stamp)
        marker.pose.position = make_point(xy, 0.35)
        marker.scale.z = 0.18
        marker.color.r = 1.0
        marker.color.g = 1.0
        marker.color.b = 1.0
        marker.color.a = 0.95
        marker.text = text
        return marker


def main(args: Optional[list[str]] = None) -> None:
    rclpy.init(args=args)
    node = TrashPushPathVisualizer()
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
