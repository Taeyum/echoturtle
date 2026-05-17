from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node
from launch_ros.parameter_descriptions import ParameterValue


def generate_launch_description():
    return LaunchDescription([
        DeclareLaunchArgument(
            "input_color_topic",
            default_value="/camera/camera/color/image_raw",
        ),
        DeclareLaunchArgument(
            "input_depth_topic",
            default_value="/camera/camera/aligned_depth_to_color/image_raw",
        ),
        DeclareLaunchArgument(
            "input_camera_info_topic",
            default_value="/camera/camera/color/camera_info",
        ),
        DeclareLaunchArgument(
            "detection_color_topic",
            default_value="/camera/detection/color/image_raw",
        ),
        DeclareLaunchArgument(
            "detection_depth_topic",
            default_value="/camera/detection/aligned_depth_to_color/image_raw",
        ),
        DeclareLaunchArgument(
            "detection_camera_info_topic",
            default_value="/camera/detection/color/camera_info",
        ),
        DeclareLaunchArgument(
            "vslam_color_topic",
            default_value="/camera/vslam/color/image_raw",
        ),
        DeclareLaunchArgument(
            "vslam_depth_topic",
            default_value="/camera/vslam/aligned_depth_to_color/image_raw",
        ),
        DeclareLaunchArgument(
            "vslam_camera_info_topic",
            default_value="/camera/vslam/color/camera_info",
        ),
        DeclareLaunchArgument("vslam_width", default_value="640"),
        DeclareLaunchArgument("vslam_height", default_value="480"),
        DeclareLaunchArgument("publish_detection_relay", default_value="true"),
        DeclareLaunchArgument("log_period_sec", default_value="5.0"),
        Node(
            package="trashbot_perception",
            executable="realsense_stream_splitter",
            name="realsense_stream_splitter",
            output="screen",
            parameters=[{
                "input_color_topic": LaunchConfiguration("input_color_topic"),
                "input_depth_topic": LaunchConfiguration("input_depth_topic"),
                "input_camera_info_topic": LaunchConfiguration("input_camera_info_topic"),
                "detection_color_topic": LaunchConfiguration("detection_color_topic"),
                "detection_depth_topic": LaunchConfiguration("detection_depth_topic"),
                "detection_camera_info_topic": LaunchConfiguration(
                    "detection_camera_info_topic"
                ),
                "vslam_color_topic": LaunchConfiguration("vslam_color_topic"),
                "vslam_depth_topic": LaunchConfiguration("vslam_depth_topic"),
                "vslam_camera_info_topic": LaunchConfiguration("vslam_camera_info_topic"),
                "vslam_width": ParameterValue(
                    LaunchConfiguration("vslam_width"), value_type=int
                ),
                "vslam_height": ParameterValue(
                    LaunchConfiguration("vslam_height"), value_type=int
                ),
                "publish_detection_relay": ParameterValue(
                    LaunchConfiguration("publish_detection_relay"), value_type=bool
                ),
                "log_period_sec": ParameterValue(
                    LaunchConfiguration("log_period_sec"), value_type=float
                ),
            }],
        ),
    ])
