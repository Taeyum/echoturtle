from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument, IncludeLaunchDescription, TimerAction
from launch.launch_description_sources import PythonLaunchDescriptionSource
from launch.substitutions import LaunchConfiguration, PathJoinSubstitution
from launch_ros.substitutions import FindPackageShare


def generate_launch_description():
    use_sim_time = LaunchConfiguration("use_sim_time")

    start_camera = LaunchConfiguration("start_camera")
    camera_script = LaunchConfiguration("camera_script")
    camera_preset = LaunchConfiguration("camera_preset")
    color_profile = LaunchConfiguration("color_profile")
    depth_profile = LaunchConfiguration("depth_profile")

    start_robot_tf = LaunchConfiguration("start_robot_tf")
    robot_model = LaunchConfiguration("robot_model")
    camera_pitch = LaunchConfiguration("camera_pitch")

    start_rtabmap = LaunchConfiguration("start_rtabmap")
    rtabmap_localization = LaunchConfiguration("rtabmap_localization")
    database_path = LaunchConfiguration("database_path")
    frame_id = LaunchConfiguration("frame_id")
    odom_topic = LaunchConfiguration("odom_topic")
    vo_frame_id = LaunchConfiguration("vo_frame_id")
    rtabmap_namespace = LaunchConfiguration("rtabmap_namespace")
    approx_sync_max_interval = LaunchConfiguration("approx_sync_max_interval")
    topic_queue_size = LaunchConfiguration("topic_queue_size")
    sync_queue_size = LaunchConfiguration("sync_queue_size")
    wait_for_transform = LaunchConfiguration("wait_for_transform")
    detection_rate = LaunchConfiguration("detection_rate")
    max_features = LaunchConfiguration("max_features")

    start_map_server = LaunchConfiguration("start_map_server")
    map_file = LaunchConfiguration("map")

    start_nav2 = LaunchConfiguration("start_nav2")
    nav2_params_file = LaunchConfiguration("nav2_params_file")
    autostart = LaunchConfiguration("autostart")
    log_level = LaunchConfiguration("log_level")

    start_motor_bridge = LaunchConfiguration("start_motor_bridge")
    cmd_vel_topic = LaunchConfiguration("cmd_vel_topic")
    max_motor_speed = LaunchConfiguration("max_motor_speed")
    min_motor_speed = LaunchConfiguration("min_motor_speed")
    max_linear_speed_mps = LaunchConfiguration("max_linear_speed_mps")
    max_angular_speed_radps = LaunchConfiguration("max_angular_speed_radps")
    cmd_timeout_s = LaunchConfiguration("cmd_timeout_s")

    vslam_width = LaunchConfiguration("vslam_width")
    vslam_height = LaunchConfiguration("vslam_height")
    publish_detection_relay = LaunchConfiguration("publish_detection_relay")

    default_robot_model = PathJoinSubstitution(
        [FindPackageShare("trashbot_description"), "urdf", "duri.urdf.xacro"]
    )
    default_nav2_params_file = PathJoinSubstitution(
        [FindPackageShare("trashbot_navigation"), "config", "nav2_duri_real.yaml"]
    )

    base_bringup = IncludeLaunchDescription(
        PythonLaunchDescriptionSource(
            PathJoinSubstitution(
                [
                    FindPackageShare("trashbot_navigation"),
                    "launch",
                    "duri_real_robot_bringup.launch.py",
                ]
            )
        ),
        launch_arguments={
            "use_sim_time": use_sim_time,
            "start_camera": start_camera,
            "camera_script": camera_script,
            "camera_preset": camera_preset,
            "color_profile": color_profile,
            "depth_profile": depth_profile,
            "start_robot_tf": start_robot_tf,
            "robot_model": robot_model,
            "camera_pitch": camera_pitch,
            "start_rtabmap": start_rtabmap,
            "rtabmap_localization": rtabmap_localization,
            "database_path": database_path,
            "rgb_topic": "/camera/vslam/color/image_raw",
            "depth_topic": "/camera/vslam/aligned_depth_to_color/image_raw",
            "camera_info_topic": "/camera/vslam/color/camera_info",
            "frame_id": frame_id,
            "odom_topic": odom_topic,
            "vo_frame_id": vo_frame_id,
            "rtabmap_namespace": rtabmap_namespace,
            "approx_sync_max_interval": approx_sync_max_interval,
            "topic_queue_size": topic_queue_size,
            "sync_queue_size": sync_queue_size,
            "wait_for_transform": wait_for_transform,
            "detection_rate": detection_rate,
            "max_features": max_features,
            "start_map_server": start_map_server,
            "map": map_file,
            "start_nav2": start_nav2,
            "nav2_params_file": nav2_params_file,
            "autostart": autostart,
            "log_level": log_level,
            "start_motor_bridge": start_motor_bridge,
            "cmd_vel_topic": cmd_vel_topic,
            "max_motor_speed": max_motor_speed,
            "min_motor_speed": min_motor_speed,
            "max_linear_speed_mps": max_linear_speed_mps,
            "max_angular_speed_radps": max_angular_speed_radps,
            "cmd_timeout_s": cmd_timeout_s,
        }.items(),
    )

    stream_splitter = IncludeLaunchDescription(
        PythonLaunchDescriptionSource(
            PathJoinSubstitution(
                [
                    FindPackageShare("trashbot_perception"),
                    "launch",
                    "realsense_stream_splitter.launch.py",
                ]
            )
        ),
        launch_arguments={
            "input_color_topic": "/camera/camera/color/image_raw",
            "input_depth_topic": "/camera/camera/aligned_depth_to_color/image_raw",
            "input_camera_info_topic": "/camera/camera/color/camera_info",
            "detection_color_topic": "/camera/detection/color/image_raw",
            "detection_depth_topic": "/camera/detection/aligned_depth_to_color/image_raw",
            "detection_camera_info_topic": "/camera/detection/color/camera_info",
            "vslam_color_topic": "/camera/vslam/color/image_raw",
            "vslam_depth_topic": "/camera/vslam/aligned_depth_to_color/image_raw",
            "vslam_camera_info_topic": "/camera/vslam/color/camera_info",
            "vslam_width": vslam_width,
            "vslam_height": vslam_height,
            "publish_detection_relay": publish_detection_relay,
        }.items(),
    )

    delayed_stream_splitter = TimerAction(period=2.0, actions=[stream_splitter])

    return LaunchDescription(
        [
            DeclareLaunchArgument("use_sim_time", default_value="false"),
            DeclareLaunchArgument("start_camera", default_value="true"),
            DeclareLaunchArgument(
                "camera_script",
                default_value="/home/jetson/S14P31C205/edge/jetson/scripts/run_realsense_color_depth_in_docker.sh",
            ),
            DeclareLaunchArgument("camera_preset", default_value="light"),
            DeclareLaunchArgument("color_profile", default_value="424x240x15"),
            DeclareLaunchArgument("depth_profile", default_value="424x240x15"),
            DeclareLaunchArgument("start_robot_tf", default_value="true"),
            DeclareLaunchArgument("robot_model", default_value=default_robot_model),
            DeclareLaunchArgument("camera_pitch", default_value="0.436332"),
            DeclareLaunchArgument("start_rtabmap", default_value="true"),
            DeclareLaunchArgument("rtabmap_localization", default_value="true"),
            DeclareLaunchArgument(
                "database_path",
                default_value="/home/jetson/.ros/rtabmap/vision_map_20260515_215408.db",
            ),
            DeclareLaunchArgument("frame_id", default_value="base_footprint"),
            DeclareLaunchArgument("odom_topic", default_value="/odom"),
            DeclareLaunchArgument("vo_frame_id", default_value="odom"),
            DeclareLaunchArgument("rtabmap_namespace", default_value="rtabmap"),
            DeclareLaunchArgument("approx_sync_max_interval", default_value="0.20"),
            DeclareLaunchArgument("topic_queue_size", default_value="30"),
            DeclareLaunchArgument("sync_queue_size", default_value="30"),
            DeclareLaunchArgument("wait_for_transform", default_value="1.0"),
            DeclareLaunchArgument("detection_rate", default_value="1"),
            DeclareLaunchArgument("max_features", default_value="800"),
            DeclareLaunchArgument("start_map_server", default_value="true"),
            DeclareLaunchArgument(
                "map",
                default_value="/home/jetson/S14P31C205/edge/jetson/maps/duri_rtabmap_20260515_221624.yaml",
            ),
            DeclareLaunchArgument("start_nav2", default_value="false"),
            DeclareLaunchArgument("nav2_params_file", default_value=default_nav2_params_file),
            DeclareLaunchArgument("autostart", default_value="true"),
            DeclareLaunchArgument("log_level", default_value="info"),
            DeclareLaunchArgument("start_motor_bridge", default_value="false"),
            DeclareLaunchArgument("cmd_vel_topic", default_value="/cmd_vel"),
            DeclareLaunchArgument("max_motor_speed", default_value="0.10"),
            DeclareLaunchArgument("min_motor_speed", default_value="0.075"),
            DeclareLaunchArgument("max_linear_speed_mps", default_value="0.04"),
            DeclareLaunchArgument("max_angular_speed_radps", default_value="0.04"),
            DeclareLaunchArgument("cmd_timeout_s", default_value="0.4"),
            DeclareLaunchArgument("vslam_width", default_value="424"),
            DeclareLaunchArgument("vslam_height", default_value="240"),
            DeclareLaunchArgument("publish_detection_relay", default_value="true"),
            base_bringup,
            delayed_stream_splitter,
        ]
    )
