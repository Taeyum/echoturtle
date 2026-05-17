"""Launch the robot heartbeat/status MQTT publisher."""

import os

from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node


def generate_launch_description():
    robot_id = LaunchConfiguration("robot_id")
    robot_name = LaunchConfiguration("robot_name")
    plogging_id = LaunchConfiguration("plogging_id")
    initial_state = LaunchConfiguration("initial_state")
    heartbeat_interval_sec = LaunchConfiguration("heartbeat_interval_sec")
    status_interval_sec = LaunchConfiguration("status_interval_sec")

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
            "initial_state",
            default_value=os.getenv("ROBOT_INITIAL_STATE", "IDLE"),
        ),
        DeclareLaunchArgument(
            "heartbeat_interval_sec",
            default_value=os.getenv("HEARTBEAT_INTERVAL_SEC", "1.0"),
        ),
        DeclareLaunchArgument(
            "status_interval_sec",
            default_value=os.getenv("ROBOT_STATUS_INTERVAL_SEC", "5.0"),
        ),
        Node(
            package="trashbot_mqtt_bridge",
            executable="robot_status_publisher",
            name="robot_status_publisher",
            output="screen",
            parameters=[{
                "robot_id": robot_id,
                "robot_name": robot_name,
                "plogging_id": plogging_id,
                "initial_state": initial_state,
                "heartbeat_interval_sec": heartbeat_interval_sec,
                "status_interval_sec": status_interval_sec,
            }],
        ),
    ])
