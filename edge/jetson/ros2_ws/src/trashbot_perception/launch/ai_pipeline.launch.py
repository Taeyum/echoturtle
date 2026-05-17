from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument, OpaqueFunction
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node


def _as_bool(value: str) -> bool:
    return value.strip().lower() in {"1", "true", "yes", "on"}


def _launch_setup(context, *args, **kwargs):
    start_detector = _as_bool(LaunchConfiguration("start_detector").perform(context))
    start_transformer = _as_bool(LaunchConfiguration("start_transformer").perform(context))
    start_aggregator = _as_bool(LaunchConfiguration("start_aggregator").perform(context))
    start_visualizer = _as_bool(LaunchConfiguration("start_visualizer").perform(context))
    no_display = _as_bool(LaunchConfiguration("no_display").perform(context))

    model = LaunchConfiguration("model").perform(context).strip()
    classes = LaunchConfiguration("classes").perform(context).strip()

    detector_args = [
        "--conf",
        LaunchConfiguration("conf").perform(context),
        "--imgsz",
        LaunchConfiguration("imgsz").perform(context),
        "--device",
        LaunchConfiguration("device").perform(context),
        "--min-depth",
        LaunchConfiguration("min_depth").perform(context),
        "--max-depth",
        LaunchConfiguration("max_depth").perform(context),
        "--depth-percentile",
        LaunchConfiguration("depth_percentile").perform(context),
    ]
    if model:
        detector_args.extend(["--model", model])
    if no_display:
        detector_args.append("--no-display")
    if classes:
        detector_args.append("--classes")
        detector_args.extend([item for item in classes.replace(",", " ").split() if item])

    actions = []

    if start_detector:
        actions.append(
            Node(
                package="trashbot_perception",
                executable="realsense_3d_publisher",
                name="realsense_3d_publisher",
                output="screen",
                arguments=detector_args,
            )
        )

    if start_transformer:
        actions.append(
            Node(
                package="trashbot_perception",
                executable="detection_transformer",
                name="detection_transformer",
                output="screen",
                arguments=[
                    "--target-frame",
                    LaunchConfiguration("target_frame").perform(context),
                ],
            )
        )

    if start_visualizer:
        actions.append(
            Node(
                package="trashbot_perception",
                executable="detection_visualizer",
                name="detection_visualizer",
                output="screen",
            )
        )

    if start_aggregator:
        actions.append(
            Node(
                package="trashbot_perception",
                executable="trash_aggregator",
                name="trash_aggregator",
                output="screen",
                parameters=[
                    {
                        "robot_short": LaunchConfiguration("robot_short").perform(context),
                        "distance_threshold_m": float(
                            LaunchConfiguration("distance_threshold_m").perform(context)
                        ),
                        "confirm_threshold_n": int(
                            LaunchConfiguration("confirm_threshold_n").perform(context)
                        ),
                    }
                ],
            )
        )

    return actions


def generate_launch_description():
    return LaunchDescription(
        [
            DeclareLaunchArgument(
                "start_detector",
                default_value="true",
                description="Start the RealSense YOLO 3D detector.",
            ),
            DeclareLaunchArgument(
                "start_transformer",
                default_value="true",
                description="Transform /detected_objects to map frame.",
            ),
            DeclareLaunchArgument(
                "start_aggregator",
                default_value="true",
                description="Merge repeated map-frame detections into /confirmed_trash.",
            ),
            DeclareLaunchArgument(
                "start_visualizer",
                default_value="true",
                description="Publish RViz markers for /detected_objects_map.",
            ),
            DeclareLaunchArgument(
                "model",
                default_value="",
                description=(
                    "YOLO model path. Empty uses realsense_3d_publisher default; "
                    "set this explicitly on Jetson if the default model is absent."
                ),
            ),
            DeclareLaunchArgument("conf", default_value="0.25"),
            DeclareLaunchArgument("imgsz", default_value="320"),
            DeclareLaunchArgument("device", default_value="cuda"),
            DeclareLaunchArgument("no_display", default_value="true"),
            DeclareLaunchArgument("min_depth", default_value="0.3"),
            DeclareLaunchArgument("max_depth", default_value="3.0"),
            DeclareLaunchArgument("depth_percentile", default_value="25"),
            DeclareLaunchArgument(
                "classes",
                default_value="",
                description="Optional allow-list, separated by spaces or commas. Example: bottle,can,cup",
            ),
            DeclareLaunchArgument("target_frame", default_value="map"),
            DeclareLaunchArgument("robot_short", default_value="duri"),
            DeclareLaunchArgument("distance_threshold_m", default_value="0.5"),
            DeclareLaunchArgument("confirm_threshold_n", default_value="3"),
            OpaqueFunction(function=_launch_setup),
        ]
    )
