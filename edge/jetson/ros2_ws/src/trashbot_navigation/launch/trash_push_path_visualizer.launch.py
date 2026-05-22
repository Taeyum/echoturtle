from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node
from launch_ros.parameter_descriptions import ParameterValue


def _float_arg(name: str):
    return ParameterValue(LaunchConfiguration(name), value_type=float)


def _bool_arg(name: str):
    return ParameterValue(LaunchConfiguration(name), value_type=bool)


def _int_arg(name: str):
    return ParameterValue(LaunchConfiguration(name), value_type=int)


def generate_launch_description():
    return LaunchDescription(
        [
            DeclareLaunchArgument("frame_id", default_value="map"),
            DeclareLaunchArgument("robot_frame", default_value="base_footprint"),
            DeclareLaunchArgument("trash_x", default_value="0.0"),
            DeclareLaunchArgument("trash_y", default_value="0.0"),
            DeclareLaunchArgument("bin_x", default_value="1.5"),
            DeclareLaunchArgument("bin_y", default_value="0.0"),
            DeclareLaunchArgument(
                "bin_target_x",
                default_value="1.5",
                description="Specific collection point inside or near the bin.",
            ),
            DeclareLaunchArgument(
                "bin_target_y",
                default_value="0.0",
                description="Specific collection point inside or near the bin.",
            ),
            DeclareLaunchArgument(
                "robot_x",
                default_value="-1.0",
                description="Manual robot start x used when use_robot_tf_start is false.",
            ),
            DeclareLaunchArgument(
                "robot_y",
                default_value="-1.0",
                description="Manual robot start y used when use_robot_tf_start is false.",
            ),
            DeclareLaunchArgument(
                "robot_yaw_deg",
                default_value="0.0",
                description="Manual robot yaw in degrees used when use_robot_tf_start is false.",
            ),
            DeclareLaunchArgument(
                "trash_contact_smooth_m",
                default_value="0.70",
                description="Bezier tangent handle length at the trash contact point.",
            ),
            DeclareLaunchArgument(
                "contact_tangent_mode",
                default_value="robot_to_drop",
                description=(
                    "robot_to_drop makes the trash contact tangent parallel to "
                    "robot->bin_target. trash_to_drop points directly from trash to bin_target."
                ),
            ),
            DeclareLaunchArgument("side_clearance_m", default_value="0.60"),
            DeclareLaunchArgument(
                "bin_curve_lateral_m",
                default_value="0.35",
                description="Legacy compatibility argument; the smooth contact curve ignores it.",
            ),
            DeclareLaunchArgument(
                "bin_curve_side",
                default_value="auto",
                description="Legacy compatibility argument; the smooth contact curve ignores it.",
            ),
            DeclareLaunchArgument(
                "bin_entry_yaw_deg",
                default_value="999.0",
                description=(
                    "Final approach yaw into bin_target in degrees. "
                    "Values outside [-360, 360] use trash->bin_target automatically."
                ),
            ),
            DeclareLaunchArgument(
                "bin_entry_offset_m",
                default_value="0.55",
                description="Distance from bin_target to the outer drop entry point.",
            ),
            DeclareLaunchArgument("robot_radius_m", default_value="0.45"),
            DeclareLaunchArgument(
                "detour_side",
                default_value="auto",
                description="auto, left, or right. auto chooses the shorter side from robot TF.",
            ),
            DeclareLaunchArgument(
                "approach_mode",
                default_value="curve",
                description="curve publishes a sampled Bezier approach; polyline keeps the cornered waypoint path.",
            ),
            DeclareLaunchArgument("curve_samples", default_value="24"),
            DeclareLaunchArgument("use_robot_tf_start", default_value="true"),
            DeclareLaunchArgument("lookup_timeout_s", default_value="0.2"),
            DeclareLaunchArgument("publish_period_s", default_value="1.0"),
            DeclareLaunchArgument("show_candidate_paths", default_value="true"),
            DeclareLaunchArgument("path_topic", default_value="/trash_push/push_path"),
            DeclareLaunchArgument(
                "approach_pose_topic", default_value="/trash_push/approach_pose"
            ),
            DeclareLaunchArgument("marker_topic", default_value="/trash_push/markers"),
            Node(
                package="trashbot_navigation",
                executable="trash_push_path_visualizer.py",
                name="trash_push_path_visualizer",
                output="screen",
                parameters=[
                    {
                        "frame_id": LaunchConfiguration("frame_id"),
                        "robot_frame": LaunchConfiguration("robot_frame"),
                        "trash_x": _float_arg("trash_x"),
                        "trash_y": _float_arg("trash_y"),
                        "bin_x": _float_arg("bin_x"),
                        "bin_y": _float_arg("bin_y"),
                        "bin_target_x": _float_arg("bin_target_x"),
                        "bin_target_y": _float_arg("bin_target_y"),
                        "robot_x": _float_arg("robot_x"),
                        "robot_y": _float_arg("robot_y"),
                        "robot_yaw_deg": _float_arg("robot_yaw_deg"),
                        "trash_contact_smooth_m": _float_arg("trash_contact_smooth_m"),
                        "contact_tangent_mode": LaunchConfiguration("contact_tangent_mode"),
                        "side_clearance_m": _float_arg("side_clearance_m"),
                        "bin_curve_lateral_m": _float_arg("bin_curve_lateral_m"),
                        "bin_curve_side": LaunchConfiguration("bin_curve_side"),
                        "bin_entry_yaw_deg": _float_arg("bin_entry_yaw_deg"),
                        "bin_entry_offset_m": _float_arg("bin_entry_offset_m"),
                        "robot_radius_m": _float_arg("robot_radius_m"),
                        "detour_side": LaunchConfiguration("detour_side"),
                        "approach_mode": LaunchConfiguration("approach_mode"),
                        "curve_samples": _int_arg("curve_samples"),
                        "use_robot_tf_start": _bool_arg("use_robot_tf_start"),
                        "lookup_timeout_s": _float_arg("lookup_timeout_s"),
                        "publish_period_s": _float_arg("publish_period_s"),
                        "show_candidate_paths": _bool_arg("show_candidate_paths"),
                        "path_topic": LaunchConfiguration("path_topic"),
                        "approach_pose_topic": LaunchConfiguration("approach_pose_topic"),
                        "marker_topic": LaunchConfiguration("marker_topic"),
                    }
                ],
            ),
        ]
    )
