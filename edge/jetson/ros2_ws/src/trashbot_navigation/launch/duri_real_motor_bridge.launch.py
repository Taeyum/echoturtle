from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node
from launch_ros.parameter_descriptions import ParameterValue


def generate_launch_description():
    return LaunchDescription(
        [
            DeclareLaunchArgument("cmd_vel_topic", default_value="/cmd_vel"),
            DeclareLaunchArgument("max_motor_speed", default_value="0.70"),
            DeclareLaunchArgument("max_linear_speed_mps", default_value="0.20"),
            DeclareLaunchArgument("max_angular_speed_radps", default_value="0.35"),
            DeclareLaunchArgument("cmd_timeout_s", default_value="0.4"),
            Node(
                package="trashbot_localization",
                executable="cmd_vel_to_motor.py",
                name="cmd_vel_to_motor",
                output="screen",
                parameters=[
                    {
                        "cmd_vel_topic": LaunchConfiguration("cmd_vel_topic"),
                        "max_motor_speed": ParameterValue(
                            LaunchConfiguration("max_motor_speed"), value_type=float
                        ),
                        "max_linear_speed_mps": ParameterValue(
                            LaunchConfiguration("max_linear_speed_mps"), value_type=float
                        ),
                        "max_angular_speed_radps": ParameterValue(
                            LaunchConfiguration("max_angular_speed_radps"), value_type=float
                        ),
                        "cmd_timeout_s": ParameterValue(
                            LaunchConfiguration("cmd_timeout_s"), value_type=float
                        ),
                    }
                ],
            ),
        ]
    )
