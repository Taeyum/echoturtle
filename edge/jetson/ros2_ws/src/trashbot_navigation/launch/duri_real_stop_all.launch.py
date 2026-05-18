from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument, ExecuteProcess
from launch.conditions import IfCondition, UnlessCondition
from launch.substitutions import LaunchConfiguration, PathJoinSubstitution
from launch_ros.substitutions import FindPackageShare


def generate_launch_description():
    include_docker_camera = LaunchConfiguration("include_docker_camera")
    stop_script = PathJoinSubstitution(
        [
            FindPackageShare("trashbot_navigation"),
            "scripts",
            "stop_real_robot_stack.sh",
        ]
    )

    stop_process = ExecuteProcess(
        cmd=[stop_script],
        output="screen",
        condition=UnlessCondition(include_docker_camera),
    )

    stop_process_with_docker = ExecuteProcess(
        cmd=[stop_script, "--include-docker-camera"],
        output="screen",
        condition=IfCondition(include_docker_camera),
    )

    return LaunchDescription(
        [
            DeclareLaunchArgument(
                "include_docker_camera",
                default_value="true",
                description="Also stop the jetson-vslam-camera Docker container.",
            ),
            stop_process_with_docker,
            stop_process,
        ]
    )
