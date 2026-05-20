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
    enable_snapshot = LaunchConfiguration("enable_snapshot").perform(context)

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
        "--detection-2d-topic", LaunchConfiguration("detection_2d_topic").perform(context),
    ]
    if _as_bool(no_display):
        detector_args.append("--no-display")
    if _as_bool(LaunchConfiguration("agnostic_nms").perform(context)):
        detector_args.append("--agnostic-nms")
    else:
        detector_args.append("--no-agnostic-nms")

    nodes = [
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

    if _as_bool(enable_snapshot):
        nodes.append(
            Node(
                package="trashbot_perception",
                executable="trash_snapshot_recorder",
                name="trash_snapshot_recorder",
                output="screen",
                parameters=[{
                    "color_topic": LaunchConfiguration("color_topic").perform(context),
                    "confirmed_topic": LaunchConfiguration("confirmed_topic").perform(context),
                    "detection_2d_topic": LaunchConfiguration("detection_2d_topic").perform(context),
                    "output_topic": LaunchConfiguration("snapshot_output_topic").perform(context),
                    "burst_size": int(LaunchConfiguration("snapshot_burst_size").perform(context)),
                    "jpeg_quality": int(
                        LaunchConfiguration("snapshot_jpeg_quality").perform(context)
                    ),
                    "snapshot_dir": LaunchConfiguration("snapshot_dir").perform(context),
                    "save_debug_image": _as_bool(
                        LaunchConfiguration("snapshot_save_debug_image").perform(context)
                    ),
                    "pending_timeout_sec": float(
                        LaunchConfiguration("snapshot_pending_timeout_sec").perform(context)
                    ),
                    "crop_margin_ratio": float(
                        LaunchConfiguration("snapshot_crop_margin_ratio").perform(context)
                    ),
                    "min_crop_size": int(
                        LaunchConfiguration("snapshot_min_crop_size").perform(context)
                    ),
                    "output_image_size": int(
                        LaunchConfiguration("snapshot_output_image_size").perform(context)
                    ),
                }],
            )
        )

    return nodes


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
            description=(
                "Inference device for PyTorch models. "
                "TensorRT engine ignores .to(device)."
            ),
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
            "agnostic_nms",
            default_value="true",
            description=(
                "true이면 같은 위치의 중복 class 후보를 confidence가 높은 bbox 위주로 정리"
            ),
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
        DeclareLaunchArgument(
            "detection_2d_topic",
            default_value="/detected_objects_2d",
            description="2D bbox metadata topic for snapshot crop generation",
        ),
        DeclareLaunchArgument(
            "enable_snapshot",
            default_value="true",
            description="/confirmed_trash 발생 시 RGB snapshot recorder를 함께 실행",
        ),
        DeclareLaunchArgument(
            "confirmed_topic",
            default_value="/confirmed_trash",
            description="Confirmed trash topic used as snapshot trigger",
        ),
        DeclareLaunchArgument(
            "snapshot_output_topic",
            default_value="/trash_snapshots",
            description="Snapshot metadata JSON topic",
        ),
        DeclareLaunchArgument(
            "snapshot_burst_size",
            default_value="3",
            description=(
                "Number of RGB frames to collect after confirmation. "
                "Even values are rounded up by the node."
            ),
        ),
        DeclareLaunchArgument(
            "snapshot_jpeg_quality",
            default_value="85",
            description="OpenCV JPEG quality for snapshot encoding",
        ),
        DeclareLaunchArgument(
            "snapshot_dir",
            default_value="/tmp/trashbot_snapshots",
            description="Local debug image output directory",
        ),
        DeclareLaunchArgument(
            "snapshot_save_debug_image",
            default_value="true",
            description="true이면 JPEG snapshot을 snapshot_dir에 저장",
        ),
        DeclareLaunchArgument(
            "snapshot_pending_timeout_sec",
            default_value="3.0",
            description="Seconds to keep a pending snapshot request before dropping it",
        ),
        DeclareLaunchArgument(
            "snapshot_crop_margin_ratio",
            default_value="0.6",
            description="bbox crop margin ratio for service/debug crop images",
        ),
        DeclareLaunchArgument(
            "snapshot_min_crop_size",
            default_value="320",
            description="Minimum crop width/height in pixels for small trash",
        ),
        DeclareLaunchArgument(
            "snapshot_output_image_size",
            default_value="320",
            description=(
                "Fixed square output size in pixels for service/debug crop images. "
                "Set 0 to keep raw crop size."
            ),
        ),
        OpaqueFunction(function=_launch_nodes),
    ])
