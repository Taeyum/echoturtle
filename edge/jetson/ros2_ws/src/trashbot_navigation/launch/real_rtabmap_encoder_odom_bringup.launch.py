from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument, IncludeLaunchDescription, TimerAction
from launch.conditions import IfCondition
from launch.launch_description_sources import PythonLaunchDescriptionSource
from launch.substitutions import Command, LaunchConfiguration, PathJoinSubstitution
from launch_ros.actions import Node
from launch_ros.parameter_descriptions import ParameterValue
from launch_ros.substitutions import FindPackageShare


def generate_launch_description():
    use_sim_time = LaunchConfiguration("use_sim_time")
    robot_model = LaunchConfiguration("robot_model")
    camera_pitch = LaunchConfiguration("camera_pitch")
    start_robot_state_publisher = LaunchConfiguration("start_robot_state_publisher")
    start_joint_state_publisher = LaunchConfiguration("start_joint_state_publisher")
    start_encoder_odom = LaunchConfiguration("start_encoder_odom")
    start_rtabmap = LaunchConfiguration("start_rtabmap")

    encoder_config = LaunchConfiguration("encoder_config")
    input_encoder_topic = LaunchConfiguration("input_encoder_topic")
    output_odom_topic = LaunchConfiguration("output_odom_topic")
    publish_encoder_tf = LaunchConfiguration("publish_encoder_tf")

    rgb_topic = LaunchConfiguration("rgb_topic")
    depth_topic = LaunchConfiguration("depth_topic")
    camera_info_topic = LaunchConfiguration("camera_info_topic")
    frame_id = LaunchConfiguration("frame_id")
    odom_frame_id = LaunchConfiguration("odom_frame_id")
    namespace = LaunchConfiguration("namespace")
    database_path = LaunchConfiguration("database_path")
    detection_rate = LaunchConfiguration("detection_rate")
    roi_ratios = LaunchConfiguration("roi_ratios")
    approx_sync_max_interval = LaunchConfiguration("approx_sync_max_interval")
    topic_queue_size = LaunchConfiguration("topic_queue_size")
    sync_queue_size = LaunchConfiguration("sync_queue_size")
    wait_for_transform = LaunchConfiguration("wait_for_transform")
    grid_range_max = LaunchConfiguration("grid_range_max")
    grid_max_ground_height = LaunchConfiguration("grid_max_ground_height")
    grid_max_obstacle_height = LaunchConfiguration("grid_max_obstacle_height")
    grid_min_cluster_size = LaunchConfiguration("grid_min_cluster_size")

    default_robot_model = PathJoinSubstitution(
        [FindPackageShare("trashbot_description"), "urdf", "mari.urdf.xacro"]
    )
    default_encoder_config = PathJoinSubstitution(
        [FindPackageShare("trashbot_localization"), "config", "encoder_odom.yaml"]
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
        condition=IfCondition(start_robot_state_publisher),
        parameters=[robot_description],
    )

    joint_state_publisher = Node(
        package="joint_state_publisher",
        executable="joint_state_publisher",
        name="joint_state_publisher",
        output="screen",
        condition=IfCondition(start_joint_state_publisher),
    )

    encoder_odom = Node(
        package="trashbot_localization",
        executable="encoder_ticks_to_wheel_odom.py",
        name="encoder_ticks_to_wheel_odom",
        output="screen",
        condition=IfCondition(start_encoder_odom),
        parameters=[
            encoder_config,
            {
                "use_sim_time": use_sim_time,
                "input_encoder_topic": input_encoder_topic,
                "output_odom_topic": output_odom_topic,
                "publish_tf": ParameterValue(publish_encoder_tf, value_type=bool),
            },
        ],
    )

    rtabmap_args = [
        "--delete_db_on_start ",
        "--Rtabmap/DetectionRate ",
        detection_rate,
        " ",
        "--Kp/RoiRatios \"",
        roi_ratios,
        "\" ",
        "--RGBD/CreateOccupancyGrid true ",
        "--Grid/FromDepth true ",
        "--Grid/RangeMax ",
        grid_range_max,
        " ",
        "--Grid/MaxGroundHeight ",
        grid_max_ground_height,
        " ",
        "--Grid/MaxObstacleHeight ",
        grid_max_obstacle_height,
        " ",
        "--Grid/MinClusterSize ",
        grid_min_cluster_size,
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
            "rgb_topic": rgb_topic,
            "depth_topic": depth_topic,
            "camera_info_topic": camera_info_topic,
            "frame_id": frame_id,
            "odom_frame_id": odom_frame_id,
            "visual_odometry": "false",
            "approx_sync": "true",
            "approx_sync_max_interval": approx_sync_max_interval,
            "qos_image": "2",
            "qos_camera_info": "2",
            "topic_queue_size": topic_queue_size,
            "sync_queue_size": sync_queue_size,
            "queue_size": sync_queue_size,
            "wait_for_transform": wait_for_transform,
            "rtabmap_viz": "true",
            "rviz": "false",
            "namespace": namespace,
            "database_path": database_path,
            "args": rtabmap_args,
        }.items(),
    )

    delayed_rtabmap = TimerAction(period=2.0, actions=[rtabmap_launch])

    return LaunchDescription(
        [
            DeclareLaunchArgument(
                "use_sim_time",
                default_value="false",
                description="Use simulation time.",
            ),
            DeclareLaunchArgument(
                "robot_model",
                default_value=default_robot_model,
                description="Robot xacro path. Defaults to the current Mari real-robot test model.",
            ),
            DeclareLaunchArgument(
                "camera_pitch",
                default_value="0.436332",
                description="Camera pitch in radians. 0.436332 rad is 25 degrees.",
            ),
            DeclareLaunchArgument(
                "start_robot_state_publisher",
                default_value="true",
                description="Publish base_footprint -> camera_link and other URDF TF.",
            ),
            DeclareLaunchArgument(
                "start_joint_state_publisher",
                default_value="true",
                description="Publish fixed/empty joint states for robot_state_publisher.",
            ),
            DeclareLaunchArgument(
                "start_encoder_odom",
                default_value="true",
                description="Convert /motor/encoder_ticks to /odom and odom TF.",
            ),
            DeclareLaunchArgument(
                "encoder_config",
                default_value=default_encoder_config,
                description="Encoder odometry calibration YAML.",
            ),
            DeclareLaunchArgument(
                "input_encoder_topic",
                default_value="/motor/encoder_ticks",
                description="Raw cumulative encoder tick topic.",
            ),
            DeclareLaunchArgument(
                "output_odom_topic",
                default_value="/odom",
                description="Encoder odometry output topic for RTAB-Map.",
            ),
            DeclareLaunchArgument(
                "publish_encoder_tf",
                default_value="true",
                description="Publish odom -> base_footprint from encoder odometry.",
            ),
            DeclareLaunchArgument(
                "start_rtabmap",
                default_value="true",
                description="Start RTAB-Map using external encoder odometry.",
            ),
            DeclareLaunchArgument(
                "rgb_topic",
                default_value="/camera/camera/color/image_raw",
                description="RealSense color image topic.",
            ),
            DeclareLaunchArgument(
                "depth_topic",
                default_value="/camera/camera/aligned_depth_to_color/image_raw",
                description="RealSense aligned depth image topic.",
            ),
            DeclareLaunchArgument(
                "camera_info_topic",
                default_value="/camera/camera/aligned_depth_to_color/camera_info",
                description="Camera info topic matching the aligned RGB-D stream.",
            ),
            DeclareLaunchArgument(
                "frame_id",
                default_value="base_footprint",
                description="Robot base frame used by RTAB-Map.",
            ),
            DeclareLaunchArgument(
                "odom_frame_id",
                default_value="odom",
                description="External odometry TF frame used by RTAB-Map.",
            ),
            DeclareLaunchArgument(
                "namespace",
                default_value="rtabmap",
                description="RTAB-Map namespace.",
            ),
            DeclareLaunchArgument(
                "database_path",
                default_value="~/.ros/rtabmap/duri_encoder_odom_rtabmap.db",
                description="RTAB-Map database path.",
            ),
            DeclareLaunchArgument(
                "detection_rate",
                default_value="1",
                description="RTAB-Map detection rate in Hz.",
            ),
            DeclareLaunchArgument(
                "roi_ratios",
                default_value="0.0 0.0 0.0 0.15",
                description="Kp/RoiRatios: left right top bottom ratios for feature filtering.",
            ),
            DeclareLaunchArgument(
                "approx_sync_max_interval",
                default_value="0.20",
                description="Approximate RGB-D sync interval.",
            ),
            DeclareLaunchArgument(
                "topic_queue_size",
                default_value="50",
                description="RTAB-Map input topic queue size.",
            ),
            DeclareLaunchArgument(
                "sync_queue_size",
                default_value="50",
                description="RTAB-Map approximate sync queue size.",
            ),
            DeclareLaunchArgument(
                "wait_for_transform",
                default_value="1.0",
                description="TF wait timeout in seconds.",
            ),
            DeclareLaunchArgument(
                "grid_range_max",
                default_value="2.5",
                description="Maximum depth range used for the 2D occupancy grid.",
            ),
            DeclareLaunchArgument(
                "grid_max_ground_height",
                default_value="0.05",
                description="Maximum ground height for occupancy grid filtering.",
            ),
            DeclareLaunchArgument(
                "grid_max_obstacle_height",
                default_value="0.45",
                description="Maximum obstacle height kept in the 2D occupancy grid.",
            ),
            DeclareLaunchArgument(
                "grid_min_cluster_size",
                default_value="20",
                description="Minimum cluster size kept in the 2D occupancy grid.",
            ),
            robot_state_publisher,
            joint_state_publisher,
            encoder_odom,
            delayed_rtabmap,
        ]
    )
