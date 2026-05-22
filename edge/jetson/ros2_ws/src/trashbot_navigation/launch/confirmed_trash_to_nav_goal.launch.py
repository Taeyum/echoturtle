from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node
from launch_ros.parameter_descriptions import ParameterValue


def generate_launch_description():
    return LaunchDescription(
        [
            DeclareLaunchArgument("input_topic", default_value="/confirmed_trash"),
            DeclareLaunchArgument("goal_topic", default_value="/goal_pose"),
            DeclareLaunchArgument(
                "candidate_topic", default_value="/trash/nav_goal_candidate"
            ),
            DeclareLaunchArgument(
                "marker_topic", default_value="/trash/nav_goal_markers"
            ),
            DeclareLaunchArgument("target_frame", default_value="map"),
            DeclareLaunchArgument("robot_frame", default_value="base_footprint"),
            DeclareLaunchArgument(
                "publish_goal",
                default_value="false",
                description=(
                    "false publishes only candidate markers/poses; true also "
                    "publishes Nav2 goals to goal_topic."
                ),
            ),
            DeclareLaunchArgument("one_goal_per_trash", default_value="true"),
            DeclareLaunchArgument("approach_distance_m", default_value="0.45"),
            DeclareLaunchArgument("close_enough_m", default_value="0.35"),
            DeclareLaunchArgument("lookup_timeout_s", default_value="0.2"),
            DeclareLaunchArgument("marker_scale_m", default_value="0.35"),
            DeclareLaunchArgument(
                "republish_period_s",
                default_value="1.0",
                description=(
                    "Republish the latest candidate pose and marker snapshot so "
                    "late RViz subscribers can see them."
                ),
            ),
            Node(
                package="trashbot_navigation",
                executable="confirmed_trash_to_nav_goal.py",
                name="confirmed_trash_to_nav_goal",
                output="screen",
                parameters=[
                    {
                        "input_topic": LaunchConfiguration("input_topic"),
                        "goal_topic": LaunchConfiguration("goal_topic"),
                        "candidate_topic": LaunchConfiguration("candidate_topic"),
                        "marker_topic": LaunchConfiguration("marker_topic"),
                        "target_frame": LaunchConfiguration("target_frame"),
                        "robot_frame": LaunchConfiguration("robot_frame"),
                        "publish_goal": ParameterValue(
                            LaunchConfiguration("publish_goal"), value_type=bool
                        ),
                        "one_goal_per_trash": ParameterValue(
                            LaunchConfiguration("one_goal_per_trash"), value_type=bool
                        ),
                        "approach_distance_m": ParameterValue(
                            LaunchConfiguration("approach_distance_m"), value_type=float
                        ),
                        "close_enough_m": ParameterValue(
                            LaunchConfiguration("close_enough_m"), value_type=float
                        ),
                        "lookup_timeout_s": ParameterValue(
                            LaunchConfiguration("lookup_timeout_s"), value_type=float
                        ),
                        "marker_scale_m": ParameterValue(
                            LaunchConfiguration("marker_scale_m"), value_type=float
                        ),
                        "republish_period_s": ParameterValue(
                            LaunchConfiguration("republish_period_s"),
                            value_type=float,
                        ),
                    }
                ],
            ),
        ]
    )
