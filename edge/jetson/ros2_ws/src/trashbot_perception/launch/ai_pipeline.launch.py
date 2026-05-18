from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument, OpaqueFunction
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node


DEFAULT_ENGINE = (
    "/home/jetson/S14P31C205/ai/models/engines/"
    "d2_yolo26s_1024_fp16.engine"
)


def _as_bool(value: str) -> bool:
    return value.lower() in {"1", "true", "yes", "on"}


def _launch_nodes(context, *args, **kwargs):
    no_display = LaunchConfiguration("no_display").perform(context)

    detector_args = [
        "--model", LaunchConfiguration("model").perform(context),
        "--imgsz", LaunchConfiguration("imgsz").perform(context),
        "--conf", LaunchConfiguration("conf").perform(context),
        "--device", LaunchConfiguration("device").perform(context),
        "--display-scale", LaunchConfiguration("display_scale").perform(context),
        "--display-every-n", LaunchConfiguration("display_every_n").perform(context),
        "--min-depth", LaunchConfiguration("min_depth").perform(context),
        "--max-depth", LaunchConfiguration("max_depth").perform(context),
        "--color-topic", LaunchConfiguration("color_topic").perform(context),
        "--depth-topic", LaunchConfiguration("depth_topic").perform(context),
        "--camera-info-topic", LaunchConfiguration("camera_info_topic").perform(context),
    ]
    if _as_bool(no_display):
        detector_args.append("--no-display")

    return [
        Node(
            package="trashbot_perception",
            executable="realsense_3d_publisher",
            name="realsense_3d_publisher",
            output="screen",
            arguments=detector_args,
        ),
        Node(
            package="trashbot_perception",
            executable="detection_transformer",
            name="detection_transformer",
            output="screen",
        ),
        Node(
            package="trashbot_perception",
            executable="detection_visualizer",
            name="detection_visualizer",
            output="screen",
        ),
        Node(
            package="trashbot_perception",
            executable="trash_aggregator",
            name="trash_aggregator",
            output="screen",
        ),
    ]


def generate_launch_description():
    return LaunchDescription([
        DeclareLaunchArgument(
            "model",
            default_value=DEFAULT_ENGINE,
            description="YOLO/TensorRT model path for RealSense detection",
        ),
        DeclareLaunchArgument(
            "imgsz",
            default_value="1024",
            description="YOLO inference image size. Must match TensorRT engine size.",
        ),
        DeclareLaunchArgument(
            "conf",
            default_value="0.15",
            description="YOLO confidence threshold",
        ),
        DeclareLaunchArgument(
            "device",
            default_value="cuda",
            description="Inference device for PyTorch models. TensorRT engine ignores .to(device).",
        ),
        DeclareLaunchArgument(
            "no_display",
            default_value="false",
            description="true이면 OpenCV RealSense detection window를 표시하지 않음",
        ),
        DeclareLaunchArgument(
            "display_scale",
            default_value="0.5",
            description="OpenCV display resize scale",
        ),
        DeclareLaunchArgument(
            "display_every_n",
            default_value="5",
            description="화면 갱신 주기. 추론/ROS publish는 매 프레임 수행",
        ),
        DeclareLaunchArgument(
            "min_depth",
            default_value="0.3",
            description="Minimum valid depth in meters",
        ),
        DeclareLaunchArgument(
            "max_depth",
            default_value="3.0",
            description="Maximum valid depth in meters",
        ),
        DeclareLaunchArgument(
            "color_topic",
            default_value="/camera/camera/color/image_raw",
            description="Color image topic for detection",
        ),
        DeclareLaunchArgument(
            "depth_topic",
            default_value="/camera/camera/aligned_depth_to_color/image_raw",
            description="Aligned depth image topic for 3D detection",
        ),
        DeclareLaunchArgument(
            "camera_info_topic",
            default_value="/camera/camera/color/camera_info",
            description="Color camera info topic",
        ),
        OpaqueFunction(function=_launch_nodes),
    ])
