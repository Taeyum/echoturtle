"""
Phase 6 시뮬레이션 검증 환경 launch.

포함:
  - Gazebo + Mari spawn (trashbot_description/gazebo_mari.launch.py include)
  - RViz marker view
  - map → odom static TF (SLAM 대체. 시뮬에선 drift 없으니 identity)
  - trash_aggregator (Phase 6 본 노드)
  - mock_detection_publisher (가짜 /detected_objects_map 발행)
  - detection_visualizer (RViz 마커)

실행:
  ros2 launch trashbot_perception phase6_sim_env.launch.py
"""

import os

from ament_index_python.packages import get_package_share_directory
from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument, IncludeLaunchDescription
from launch.conditions import IfCondition
from launch.launch_description_sources import PythonLaunchDescriptionSource
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node


def generate_launch_description():
    use_rviz = LaunchConfiguration('use_rviz')

    perception_share = get_package_share_directory('trashbot_perception')
    gazebo_launch_file = os.path.join(
        get_package_share_directory('trashbot_description'),
        'launch',
        'gazebo_mari.launch.py',
    )
    rviz_config_file = os.path.join(
        perception_share,
        'rviz',
        'phase6_perception_debug.rviz',
    )

    gazebo_mari = IncludeLaunchDescription(
        PythonLaunchDescriptionSource(gazebo_launch_file),
    )

    # SLAM 대체: 시뮬레이션 환경에서 map ≡ odom 으로 가정 (drift 0)
    map_to_odom_tf = Node(
        package='tf2_ros',
        executable='static_transform_publisher',
        name='map_to_odom_static_tf',
        arguments=['0', '0', '0', '0', '0', '0', 'map', 'odom'],
        output='screen',
    )

    # 트랙 가상 휠 joint state 발행 (Gazebo가 ROS TF로 발행하지 않아 RViz RobotModel 표시용)
    # use_sim_time=True 필수: Gazebo /clock 사용. robot_state_publisher와 시계 맞춰야
    # stamp 비교에서 stale로 판단되어 무시되지 않음.
    joint_state_publisher = Node(
        package='joint_state_publisher',
        executable='joint_state_publisher',
        name='joint_state_publisher',
        output='screen',
        parameters=[{'use_sim_time': True}],
    )

    trash_aggregator = Node(
        package='trashbot_perception',
        executable='trash_aggregator',
        name='trash_aggregator',
        output='screen',
    )

    mock_detection_publisher = Node(
        package='trashbot_perception',
        executable='mock_detection_publisher',
        name='mock_detection_publisher',
        output='screen',
    )

    detection_visualizer = Node(
        package='trashbot_perception',
        executable='detection_visualizer',
        name='detection_visualizer',
        output='screen',
    )

    rviz = Node(
        package='rviz2',
        executable='rviz2',
        name='rviz2',
        arguments=['-d', rviz_config_file],
        output='screen',
        condition=IfCondition(use_rviz),
        parameters=[{'use_sim_time': True}],
    )

    return LaunchDescription([
        DeclareLaunchArgument(
            'use_rviz',
            default_value='true',
            description='Start RViz with fake trash and detection markers.',
        ),
        gazebo_mari,
        map_to_odom_tf,
        joint_state_publisher,
        trash_aggregator,
        mock_detection_publisher,
        detection_visualizer,
        rviz,
    ])
