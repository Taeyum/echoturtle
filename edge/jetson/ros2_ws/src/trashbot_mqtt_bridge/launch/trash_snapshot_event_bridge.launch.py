"""Launch the snapshot metadata -> MQTT event bridge with optional photo upload."""

import os

from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node
from launch_ros.parameter_descriptions import ParameterValue


def generate_launch_description():
    robot_id = LaunchConfiguration("robot_id")
    robot_name = LaunchConfiguration("robot_name")
    plogging_id = LaunchConfiguration("plogging_id")
    input_topic = LaunchConfiguration("input_topic")
    upload_enabled = LaunchConfiguration("upload_enabled")

    return LaunchDescription([
        DeclareLaunchArgument(
            "robot_id",
            default_value=os.getenv("ROBOT_ID", "turtle_small_001"),
        ),
        DeclareLaunchArgument(
            "robot_name",
            default_value=os.getenv("ROBOT_NAME", "작은 거북이"),
        ),
        DeclareLaunchArgument(
            "plogging_id",
            default_value=os.getenv("PLOGGING_ID", "plogging_dev_001"),
        ),
        DeclareLaunchArgument(
            "input_topic",
            default_value="/trash_snapshots",
        ),
        DeclareLaunchArgument(
            "upload_enabled",
            default_value=os.getenv("TRASH_PHOTO_UPLOAD_ENABLED", "false"),
        ),
        Node(
            package="trashbot_mqtt_bridge",
            executable="trash_snapshot_event_bridge",
            name="trash_snapshot_event_bridge",
            output="screen",
            parameters=[{
                "robot_id": robot_id,
                "robot_name": robot_name,
                "plogging_id": plogging_id,
                "input_topic": input_topic,
                "upload_enabled": ParameterValue(upload_enabled, value_type=bool),
            }],
        ),
    ])
