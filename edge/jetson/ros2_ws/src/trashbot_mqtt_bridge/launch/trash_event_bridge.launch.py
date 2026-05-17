"""Launch the confirmed trash -> MQTT event bridge."""

import os

from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node


def generate_launch_description():
    robot_id = LaunchConfiguration("robot_id")
    robot_name = LaunchConfiguration("robot_name")
    plogging_id = LaunchConfiguration("plogging_id")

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
        Node(
            package="trashbot_mqtt_bridge",
            executable="trash_event_bridge",
            name="trash_event_bridge",
            output="screen",
            parameters=[{
                "robot_id": robot_id,
                "robot_name": robot_name,
                "plogging_id": plogging_id,
            }],
        ),
    ])
