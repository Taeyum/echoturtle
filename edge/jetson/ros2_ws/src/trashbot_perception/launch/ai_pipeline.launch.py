from launch import LaunchDescription
from launch_ros.actions import Node


def generate_launch_description():
    return LaunchDescription([
        Node(
            package='trashbot_perception',
            executable='realsense_3d_publisher',
            name='realsense_3d_publisher',
            output='screen',
        ),
        Node(
            package='trashbot_perception',
            executable='detection_transformer',
            name='detection_transformer',
            output='screen',
        ),
        Node(
            package='trashbot_perception',
            executable='detection_visualizer',
            name='detection_visualizer',
            output='screen',
        ),
        Node(
            package='trashbot_perception',
            executable='trash_aggregator',
            name='trash_aggregator',
            output='screen',
        ),
    ])
