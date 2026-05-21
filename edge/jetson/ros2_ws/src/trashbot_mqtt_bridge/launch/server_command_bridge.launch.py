"""Launch the backend MQTT command -> ROS2 command bridge."""

import os

from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node


def generate_launch_description():
    robot_id = LaunchConfiguration("robot_id")
    command_topic = LaunchConfiguration("command_topic")

    return LaunchDescription([
        DeclareLaunchArgument(
            "robot_id",
            default_value=os.getenv("ROBOT_ID", "turtle_small_001"),
        ),
        DeclareLaunchArgument(
            "command_topic",
            default_value=os.getenv("ROS_COMMAND_TOPIC", "/commands"),
        ),
        Node(
            package="trashbot_mqtt_bridge",
            executable="server_command_bridge",
            name="server_command_bridge",
            output="screen",
            parameters=[{
                "robot_id": robot_id,
                "command_topic": command_topic,
            }],
        ),
    ])
