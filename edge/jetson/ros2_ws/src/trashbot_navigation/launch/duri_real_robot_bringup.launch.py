from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument, ExecuteProcess, IncludeLaunchDescription, TimerAction
from launch.conditions import IfCondition, UnlessCondition
from launch.launch_description_sources import PythonLaunchDescriptionSource
from launch.substitutions import Command, LaunchConfiguration, PathJoinSubstitution
from launch_ros.actions import Node
from launch_ros.parameter_descriptions import ParameterValue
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
    rgb_topic = LaunchConfiguration("rgb_topic")
    depth_topic = LaunchConfiguration("depth_topic")
    camera_info_topic = LaunchConfiguration("camera_info_topic")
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

    default_robot_model = PathJoinSubstitution(
        [FindPackageShare("trashbot_description"), "urdf", "duri.urdf.xacro"]
    )
    default_nav2_params_file = PathJoinSubstitution(
        [FindPackageShare("trashbot_navigation"), "config", "nav2_duri_real.yaml"]
    )

    camera_process = ExecuteProcess(
        cmd=[camera_script, camera_preset, color_profile, depth_profile],
        output="screen",
        condition=IfCondition(start_camera),
    )

    robot_description = {
        "robot_description": ParameterValue(
            Command(["xacro ", robot_model, " camera_pitch:=", camera_pitch]),
            value_type=str,
        )
    }

    robot_state_publisher = Node(
        package="robot_state_publisher",
        executable="robot_state_publisher",
        name="robot_state_publisher",
        output="screen",
        condition=IfCondition(start_robot_tf),
        parameters=[robot_description],
    )

    joint_state_publisher = Node(
        package="joint_state_publisher",
        executable="joint_state_publisher",
        name="joint_state_publisher",
        output="screen",
        condition=IfCondition(start_robot_tf),
    )

    rtabmap_args = [
        "--Rtabmap/DetectionRate ",
        detection_rate,
        " ",
        "--Vis/MaxFeatures ",
        max_features,
        " ",
        "--Kp/MaxFeatures ",
        max_features,
        " ",
        "--Reg/Force3DoF true ",
        "--RGBD/ForceOdom3DoF true ",
        "--Optimizer/GravitySigma 0",
    ]

    rtabmap_launch = IncludeLaunchDescription(
        PythonLaunchDescriptionSource(
            PathJoinSubstitution(
                [FindPackageShare("rtabmap_launch"), "launch", "rtabmap.launch.py"]
            )
        ),
        condition=IfCondition(start_rtabmap),
        launch_arguments={
            "use_sim_time": use_sim_time,
            "localization": rtabmap_localization,
            "rgb_topic": rgb_topic,
            "depth_topic": depth_topic,
            "camera_info_topic": camera_info_topic,
            "frame_id": frame_id,
            "odom_topic": odom_topic,
            "vo_frame_id": vo_frame_id,
            "visual_odometry": "true",
            "approx_sync": "true",
            "approx_sync_max_interval": approx_sync_max_interval,
            "qos_image": "2",
            "qos_camera_info": "2",
            "topic_queue_size": topic_queue_size,
            "sync_queue_size": sync_queue_size,
            "queue_size": sync_queue_size,
            "wait_for_transform": wait_for_transform,
            "rtabmap_viz": "false",
            "rviz": "false",
            "namespace": rtabmap_namespace,
            "database_path": database_path,
            "args": rtabmap_args,
        }.items(),
    )

    map_server = Node(
        package="nav2_map_server",
        executable="map_server",
        name="map_server",
        output="screen",
        condition=IfCondition(start_map_server),
        parameters=[
            {
                "use_sim_time": use_sim_time,
                "yaml_filename": map_file,
                "topic_name": "map",
                "frame_id": "map",
            }
        ],
        arguments=["--ros-args", "--log-level", log_level],
    )

    map_lifecycle_manager = Node(
        package="nav2_lifecycle_manager",
        executable="lifecycle_manager",
        name="lifecycle_manager_map_server",
        output="screen",
        condition=IfCondition(start_map_server),
        parameters=[
            {"use_sim_time": use_sim_time},
            {"autostart": autostart},
            {"node_names": ["map_server"]},
        ],
        arguments=["--ros-args", "--log-level", log_level],
    )

    nav2_launch = IncludeLaunchDescription(
        PythonLaunchDescriptionSource(
            PathJoinSubstitution(
                [
                    FindPackageShare("nav2_bringup"),
                    "launch",
                    "navigation_launch.py",
                ]
            )
        ),
        condition=IfCondition(start_nav2),
        launch_arguments={
            "use_sim_time": use_sim_time,
            "namespace": "",
            "autostart": autostart,
            "params_file": nav2_params_file,
            "use_composition": "False",
            "use_respawn": "False",
            "log_level": log_level,
        }.items(),
    )

    motor_bridge = Node(
        package="trashbot_localization",
        executable="cmd_vel_to_motor.py",
        name="cmd_vel_to_motor",
        output="screen",
        condition=IfCondition(start_motor_bridge),
        parameters=[
            {
                "cmd_vel_topic": cmd_vel_topic,
                "max_motor_speed": ParameterValue(max_motor_speed, value_type=float),
                "min_motor_speed": ParameterValue(min_motor_speed, value_type=float),
                "max_linear_speed_mps": ParameterValue(max_linear_speed_mps, value_type=float),
                "max_angular_speed_radps": ParameterValue(
                    max_angular_speed_radps, value_type=float
                ),
                "cmd_timeout_s": ParameterValue(cmd_timeout_s, value_type=float),
            }
        ],
    )

    delayed_localization = TimerAction(
        period=4.0,
        actions=[
            rtabmap_launch,
            map_server,
            map_lifecycle_manager,
        ],
    )

    delayed_nav2 = TimerAction(
        period=8.0,
        actions=[nav2_launch],
    )

    return LaunchDescription(
        [
            DeclareLaunchArgument("use_sim_time", default_value="false"),
            DeclareLaunchArgument(
                "start_camera",
                default_value="true",
                description="Start the RealSense Docker RGB-D camera process.",
            ),
            DeclareLaunchArgument(
                "camera_script",
                default_value="/home/jetson/S14P31C205/edge/jetson/scripts/run_realsense_color_depth_in_docker.sh",
                description="Jetson host script that starts the RealSense Docker camera.",
            ),
            DeclareLaunchArgument("camera_preset", default_value="light"),
            DeclareLaunchArgument("color_profile", default_value="424x240x15"),
            DeclareLaunchArgument("depth_profile", default_value="424x240x15"),
            DeclareLaunchArgument(
                "start_robot_tf",
                default_value="true",
                description="Publish robot_description, base, and camera TF.",
            ),
            DeclareLaunchArgument("robot_model", default_value=default_robot_model),
            DeclareLaunchArgument(
                "camera_pitch",
                default_value="0.436332",
                description="Camera pitch in radians. 0.436332 is 25 degrees.",
            ),
            DeclareLaunchArgument(
                "start_rtabmap",
                default_value="true",
                description="Start RTAB-Map RGB-D visual odometry and mapping/localization.",
            ),
            DeclareLaunchArgument(
                "rtabmap_localization",
                default_value="true",
                description=(
                    "Use true to localize in an existing database, false to build a new map."
                ),
            ),
            DeclareLaunchArgument(
                "database_path",
                default_value="/home/jetson/.ros/rtabmap/vision_map_20260515_215408.db",
                description="Existing RTAB-Map DB used for localization.",
            ),
            DeclareLaunchArgument("rgb_topic", default_value="/camera/camera/color/image_raw"),
            DeclareLaunchArgument(
                "depth_topic",
                default_value="/camera/camera/aligned_depth_to_color/image_raw",
            ),
            DeclareLaunchArgument(
                "camera_info_topic",
                default_value="/camera/camera/color/camera_info",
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
            DeclareLaunchArgument(
                "start_map_server",
                default_value="true",
                description="Publish the saved 2D occupancy grid as /map.",
            ),
            DeclareLaunchArgument(
                "map",
                default_value="/home/jetson/S14P31C205/edge/jetson/maps/duri_rtabmap_20260515_221624.yaml",
                description="Saved occupancy grid YAML for map_server and Nav2.",
            ),
            DeclareLaunchArgument(
                "start_nav2",
                default_value="false",
                description="Start Nav2 after localization. Keep false while checking pose visualization.",
            ),
            DeclareLaunchArgument("nav2_params_file", default_value=default_nav2_params_file),
            DeclareLaunchArgument("autostart", default_value="true"),
            DeclareLaunchArgument("log_level", default_value="info"),
            DeclareLaunchArgument(
                "start_motor_bridge",
                default_value="false",
                description="Start /cmd_vel -> MDD10A bridge. Requires GPIO permission, usually sudo -E.",
            ),
            DeclareLaunchArgument("cmd_vel_topic", default_value="/cmd_vel"),
            DeclareLaunchArgument("max_motor_speed", default_value="0.10"),
            DeclareLaunchArgument("min_motor_speed", default_value="0.075"),
            DeclareLaunchArgument("max_linear_speed_mps", default_value="0.04"),
            DeclareLaunchArgument("max_angular_speed_radps", default_value="0.04"),
            DeclareLaunchArgument("cmd_timeout_s", default_value="0.4"),
            camera_process,
            robot_state_publisher,
            joint_state_publisher,
            delayed_localization,
            delayed_nav2,
            motor_bridge,
        ]
    )
