from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument
from launch.conditions import IfCondition, UnlessCondition
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node


DEFAULT_MODEL = "/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine"


def generate_launch_description():
    model = LaunchConfiguration("model")
    conf = LaunchConfiguration("conf")
    imgsz = LaunchConfiguration("imgsz")
    device = LaunchConfiguration("device")
    min_depth = LaunchConfiguration("min_depth")
    max_depth = LaunchConfiguration("max_depth")
    display = LaunchConfiguration("display")
    display_scale = LaunchConfiguration("display_scale")
    target_frame = LaunchConfiguration("target_frame")
    robot_short = LaunchConfiguration("robot_short")
    start_transformer = LaunchConfiguration("start_transformer")
    start_aggregator = LaunchConfiguration("start_aggregator")
    start_visualizer = LaunchConfiguration("start_visualizer")
    log_level = LaunchConfiguration("log_level")

    detector_args = [
        "--model", model,
        "--conf", conf,
        "--imgsz", imgsz,
        "--device", device,
        "--min-depth", min_depth,
        "--max-depth", max_depth,
    ]

    detector_headless = Node(
        package="trashbot_perception",
        executable="realsense_3d_publisher",
        name="realsense_3d_publisher",
        output="screen",
        condition=UnlessCondition(display),
        arguments=detector_args + [
            "--no-display",
            "--ros-args", "--log-level", log_level,
        ],
    )

    detector_display = Node(
        package="trashbot_perception",
        executable="realsense_3d_publisher",
        name="realsense_3d_publisher",
        output="screen",
        condition=IfCondition(display),
        arguments=detector_args + [
            "--display-scale", display_scale,
            "--ros-args", "--log-level", log_level,
        ],
    )

    transformer = Node(
        package="trashbot_perception",
        executable="detection_transformer",
        name="detection_transformer",
        output="screen",
        condition=IfCondition(start_transformer),
        arguments=[
            "--target-frame", target_frame,
            "--ros-args", "--log-level", log_level,
        ],
    )

    aggregator = Node(
        package="trashbot_perception",
        executable="trash_aggregator",
        name="trash_aggregator",
        output="screen",
        condition=IfCondition(start_aggregator),
        parameters=[{"robot_short": robot_short}],
        arguments=["--ros-args", "--log-level", log_level],
    )

    visualizer = Node(
        package="trashbot_perception",
        executable="detection_visualizer",
        name="detection_visualizer",
        output="screen",
        condition=IfCondition(start_visualizer),
        arguments=["--ros-args", "--log-level", log_level],
    )

    return LaunchDescription([
        DeclareLaunchArgument(
            "model",
            default_value=DEFAULT_MODEL,
            description="YOLO .pt/.onnx/.engine path for RealSense detection.",
        ),
        DeclareLaunchArgument(
            "conf",
            default_value="0.15",
            description="YOLO confidence threshold.",
        ),
        DeclareLaunchArgument(
            "imgsz",
            default_value="1024",
            description="YOLO input image size. Must match TensorRT engine build size.",
        ),
        DeclareLaunchArgument(
            "device",
            default_value="cuda",
            description="YOLO inference device.",
        ),
        DeclareLaunchArgument(
            "min_depth",
            default_value="0.3",
            description="Minimum accepted object depth in meters.",
        ),
        DeclareLaunchArgument(
            "max_depth",
            default_value="3.0",
            description="Maximum accepted object depth in meters.",
        ),
        DeclareLaunchArgument(
            "display",
            default_value="false",
            description="Show OpenCV detection window. Uses --no-display when false.",
        ),
        DeclareLaunchArgument(
            "display_scale",
            default_value="0.5",
            description="OpenCV display scale when display:=true.",
        ),
        DeclareLaunchArgument(
            "target_frame",
            default_value="odom",
            description="TF target frame. Use odom for manual tests, map with RTAB-Map.",
        ),
        DeclareLaunchArgument(
            "robot_short",
            default_value="duri",
            description="Short robot id used in trash_id generation.",
        ),
        DeclareLaunchArgument(
            "start_transformer",
            default_value="true",
            description="Start camera-frame to target-frame transformer.",
        ),
        DeclareLaunchArgument(
            "start_aggregator",
            default_value="true",
            description="Start multi-frame dedup/confirmation node.",
        ),
        DeclareLaunchArgument(
            "start_visualizer",
            default_value="false",
            description="Start RViz marker visualizer.",
        ),
        DeclareLaunchArgument(
            "log_level",
            default_value="info",
            description="ROS log level for perception nodes.",
        ),
        detector_headless,
        detector_display,
        transformer,
        aggregator,
        visualizer,
    ])
