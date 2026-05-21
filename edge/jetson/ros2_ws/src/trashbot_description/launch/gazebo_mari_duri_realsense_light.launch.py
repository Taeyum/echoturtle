from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument, IncludeLaunchDescription, SetEnvironmentVariable, TimerAction
from launch.conditions import IfCondition
from launch.launch_description_sources import PythonLaunchDescriptionSource
from launch.substitutions import Command, LaunchConfiguration, PathJoinSubstitution
from launch_ros.actions import Node
from launch_ros.parameter_descriptions import ParameterValue
from launch_ros.substitutions import FindPackageShare


def generate_launch_description():
    world = LaunchConfiguration("world")
    gui = LaunchConfiguration("gui")
    pause = LaunchConfiguration("pause")
    verbose = LaunchConfiguration("verbose")
    use_mesh_visual = LaunchConfiguration("use_mesh_visual")
    use_sim_time = LaunchConfiguration("use_sim_time")
    sim_camera_update_rate = LaunchConfiguration("sim_camera_update_rate")
    sim_camera_width = LaunchConfiguration("sim_camera_width")
    sim_camera_height = LaunchConfiguration("sim_camera_height")
    sim_camera_visualize = LaunchConfiguration("sim_camera_visualize")
    camera_pitch = LaunchConfiguration("camera_pitch")
    mari_model = LaunchConfiguration("mari_model")
    duri_model = LaunchConfiguration("duri_model")
    mari_y = LaunchConfiguration("mari_y")
    duri_y = LaunchConfiguration("duri_y")
    duri_z = LaunchConfiguration("duri_z")
    duri_frame_prefix = LaunchConfiguration("duri_frame_prefix")
    duri_topic_prefix = LaunchConfiguration("duri_topic_prefix")
    mari_mesh_file = LaunchConfiguration("mari_mesh_file")
    duri_mesh_file = LaunchConfiguration("duri_mesh_file")

    default_world = PathJoinSubstitution(
        [FindPackageShare("trashbot_description"), "worlds", "mari_camera_test.world"]
    )
    default_mari_model = PathJoinSubstitution(
        [FindPackageShare("trashbot_description"), "urdf", "mari.urdf.xacro"]
    )
    default_duri_model = PathJoinSubstitution(
        [FindPackageShare("trashbot_description"), "urdf", "duri.urdf.xacro"]
    )

    mari_description = {
        "robot_description": ParameterValue(
            Command(
                [
                    "xacro ",
                    mari_model,
                    " use_mesh_visual:=",
                    use_mesh_visual,
                    " mesh_file:=",
                    mari_mesh_file,
                    " sim_camera_update_rate:=",
                    sim_camera_update_rate,
                    " sim_camera_width:=",
                    sim_camera_width,
                    " sim_camera_height:=",
                    sim_camera_height,
                    " sim_camera_visualize:=",
                    sim_camera_visualize,
                    " camera_pitch:=",
                    camera_pitch,
                ]
            ),
            value_type=str,
        ),
        "use_sim_time": use_sim_time,
    }
    duri_description = {
        "robot_description": ParameterValue(
            Command(
                [
                    "xacro ",
                    duri_model,
                    " use_mesh_visual:=",
                    use_mesh_visual,
                    " sim_camera_update_rate:=",
                    sim_camera_update_rate,
                    " sim_camera_width:=",
                    sim_camera_width,
                    " sim_camera_height:=",
                    sim_camera_height,
                    " sim_camera_visualize:=",
                    sim_camera_visualize,
                    " camera_pitch:=",
                    camera_pitch,
                    " mesh_file:=",
                    duri_mesh_file,
                    " frame_prefix:=",
                    duri_frame_prefix,
                    " topic_prefix:=",
                    duri_topic_prefix,
                ]
            ),
            value_type=str,
        ),
        "use_sim_time": use_sim_time,
        # Duri is spawned for visual comparison here, so prefix TF to avoid
        # clashing with Mari's base_link/camera_link frame names.
        "frame_prefix": duri_frame_prefix,
    }

    gzserver = IncludeLaunchDescription(
        PythonLaunchDescriptionSource(
            PathJoinSubstitution([FindPackageShare("gazebo_ros"), "launch", "gzserver.launch.py"])
        ),
        launch_arguments={
            "world": world,
            "pause": pause,
            "verbose": verbose,
        }.items(),
    )
    gzclient = IncludeLaunchDescription(
        PythonLaunchDescriptionSource(
            PathJoinSubstitution([FindPackageShare("gazebo_ros"), "launch", "gzclient.launch.py"])
        ),
        launch_arguments={"verbose": verbose}.items(),
        condition=IfCondition(gui),
    )

    mari_robot_state_publisher = Node(
        package="robot_state_publisher",
        executable="robot_state_publisher",
        name="mari_robot_state_publisher",
        output="screen",
        parameters=[mari_description],
    )
    duri_robot_state_publisher = Node(
        package="robot_state_publisher",
        executable="robot_state_publisher",
        namespace="duri",
        name="duri_robot_state_publisher",
        output="screen",
        parameters=[duri_description],
    )

    spawn_mari = TimerAction(
        period=6.0,
        actions=[
            Node(
                package="gazebo_ros",
                executable="spawn_entity.py",
                name="spawn_mari",
                output="screen",
                arguments=[
                    "-entity",
                    "mari",
                    "-topic",
                    "robot_description",
                    "-timeout",
                    "90",
                    "-package_to_model",
                    "-x",
                    "0.0",
                    "-y",
                    mari_y,
                    "-z",
                    "0.0",
                ],
            )
        ],
    )
    spawn_duri = TimerAction(
        period=8.0,
        actions=[
            Node(
                package="gazebo_ros",
                executable="spawn_entity.py",
                name="spawn_duri",
                output="screen",
                arguments=[
                    "-entity",
                    "duri",
                    "-topic",
                    "/duri/robot_description",
                    "-timeout",
                    "90",
                    "-package_to_model",
                    "-x",
                    "0.0",
                    "-y",
                    duri_y,
                    "-z",
                    duri_z,
                ],
            )
        ],
    )

    return LaunchDescription(
        [
            DeclareLaunchArgument(
                "world",
                default_value=default_world,
                description="Gazebo world file. Defaults to the light camera test world.",
            ),
            DeclareLaunchArgument("gui", default_value="true", description="Start gzclient."),
            DeclareLaunchArgument("pause", default_value="false", description="Start Gazebo paused."),
            DeclareLaunchArgument("verbose", default_value="true", description="Print Gazebo debug logs."),
            DeclareLaunchArgument(
                "use_mesh_visual",
                default_value="true",
                description="Use Mari and Duri shell-removed STL visuals by default.",
            ),
            DeclareLaunchArgument(
                "sim_camera_update_rate",
                default_value="15",
                description="RealSense light matched camera FPS.",
            ),
            DeclareLaunchArgument(
                "sim_camera_width",
                default_value="424",
                description="RealSense light matched RGB-D image width.",
            ),
            DeclareLaunchArgument(
                "sim_camera_height",
                default_value="240",
                description="RealSense light matched RGB-D image height.",
            ),
            DeclareLaunchArgument(
                "sim_camera_visualize",
                default_value="false",
                description="Disable Gazebo camera visualization for lower render load.",
            ),
            DeclareLaunchArgument(
                "camera_pitch",
                default_value="0.0",
                description="Mari and Duri camera_link pitch in radians. Use 0.436332 for 25 degrees.",
            ),
            DeclareLaunchArgument("use_sim_time", default_value="true", description="Use Gazebo time."),
            DeclareLaunchArgument(
                "mari_model",
                default_value=default_mari_model,
                description="Absolute path to the Mari xacro file.",
            ),
            DeclareLaunchArgument(
                "duri_model",
                default_value=default_duri_model,
                description="Absolute path to the Duri xacro file.",
            ),
            DeclareLaunchArgument("mari_y", default_value="0.45", description="Mari spawn y offset."),
            DeclareLaunchArgument("duri_y", default_value="-0.45", description="Duri spawn y offset."),
            DeclareLaunchArgument("duri_z", default_value="0.05", description="Duri spawn z offset."),
            DeclareLaunchArgument(
                "duri_frame_prefix",
                default_value="duri/",
                description="TF frame prefix for the Duri robot in multi-robot Gazebo tests.",
            ),
            DeclareLaunchArgument(
                "duri_topic_prefix",
                default_value="/duri",
                description="ROS topic prefix for Duri Gazebo sensor and odometry topics.",
            ),
            DeclareLaunchArgument(
                "mari_mesh_file",
                default_value="package://trashbot_description/meshes/mari_visual_mesh_without_housing.stl",
                description="Mari visual mesh URI for multi-robot Gazebo tests.",
            ),
            DeclareLaunchArgument(
                "duri_mesh_file",
                default_value="package://trashbot_description/meshes/duri_visual_mesh_without_housing.stl",
                description="Duri visual mesh URI for multi-robot Gazebo tests.",
            ),
            SetEnvironmentVariable("GAZEBO_MODEL_DATABASE_URI", ""),
            gzserver,
            gzclient,
            mari_robot_state_publisher,
            duri_robot_state_publisher,
            spawn_mari,
            spawn_duri,
        ]
    )
