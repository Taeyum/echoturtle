from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument, IncludeLaunchDescription, TimerAction
from launch.conditions import IfCondition
from launch.launch_description_sources import PythonLaunchDescriptionSource
from launch.substitutions import LaunchConfiguration, PathJoinSubstitution
from launch_ros.actions import Node
from launch_ros.substitutions import FindPackageShare


def generate_launch_description():
    use_sim_time = LaunchConfiguration("use_sim_time")
    autostart = LaunchConfiguration("autostart")
    params_file = LaunchConfiguration("params_file")
    map_file = LaunchConfiguration("map")
    start_gazebo = LaunchConfiguration("start_gazebo")
    start_nav2 = LaunchConfiguration("start_nav2")
    gui = LaunchConfiguration("gui")
    verbose = LaunchConfiguration("verbose")
    world = LaunchConfiguration("world")
    log_level = LaunchConfiguration("log_level")

    default_params_file = PathJoinSubstitution(
        [FindPackageShare("trashbot_navigation"), "config", "nav2_duri_gazebo.yaml"]
    )
    default_map = PathJoinSubstitution(
        [FindPackageShare("trashbot_navigation"), "maps", "duri_nav2_empty.yaml"]
    )
    default_world = PathJoinSubstitution(
        [FindPackageShare("trashbot_description"), "worlds", "duri_camera_test.world"]
    )

    gazebo_duri = IncludeLaunchDescription(
        PythonLaunchDescriptionSource(
            PathJoinSubstitution(
                [
                    FindPackageShare("trashbot_description"),
                    "launch",
                    "gazebo_duri_realsense_light.launch.py",
                ]
            )
        ),
        condition=IfCondition(start_gazebo),
        launch_arguments={
            "world": world,
            "gui": gui,
            "verbose": verbose,
            "use_mesh_visual": "true",
            "use_sim_time": use_sim_time,
        }.items(),
    )

    map_to_odom_static_tf = Node(
        package="tf2_ros",
        executable="static_transform_publisher",
        name="map_to_odom_static_tf",
        output="screen",
        condition=IfCondition(start_nav2),
        arguments=[
            "--frame-id",
            "map",
            "--child-frame-id",
            "odom",
        ],
    )

    map_server = Node(
        package="nav2_map_server",
        executable="map_server",
        name="map_server",
        output="screen",
        condition=IfCondition(start_nav2),
        parameters=[
            params_file,
            {
                "use_sim_time": use_sim_time,
                "yaml_filename": map_file,
            },
        ],
        arguments=["--ros-args", "--log-level", log_level],
    )

    map_lifecycle_manager = Node(
        package="nav2_lifecycle_manager",
        executable="lifecycle_manager",
        name="lifecycle_manager_map_server",
        output="screen",
        condition=IfCondition(start_nav2),
        parameters=[
            {"use_sim_time": use_sim_time},
            {"autostart": autostart},
            {"node_names": ["map_server"]},
        ],
        arguments=["--ros-args", "--log-level", log_level],
    )

    navigation_launch = IncludeLaunchDescription(
        PythonLaunchDescriptionSource(
            PathJoinSubstitution(
                [FindPackageShare("nav2_bringup"), "launch", "navigation_launch.py"]
            )
        ),
        condition=IfCondition(start_nav2),
        launch_arguments={
            "use_sim_time": use_sim_time,
            "autostart": autostart,
            "params_file": params_file,
            "use_composition": "False",
            "use_respawn": "False",
            "log_level": log_level,
        }.items(),
    )

    nav2_after_gazebo = TimerAction(
        period=8.0,
        actions=[
            map_to_odom_static_tf,
            map_server,
            map_lifecycle_manager,
            navigation_launch,
        ],
    )

    return LaunchDescription(
        [
            DeclareLaunchArgument(
                "use_sim_time",
                default_value="true",
                description="Use Gazebo simulation time.",
            ),
            DeclareLaunchArgument(
                "autostart",
                default_value="true",
                description="Automatically activate Nav2 lifecycle nodes.",
            ),
            DeclareLaunchArgument(
                "params_file",
                default_value=default_params_file,
                description="Nav2 parameter YAML.",
            ),
            DeclareLaunchArgument(
                "map",
                default_value=default_map,
                description="Static map YAML for Duri Nav2 smoke tests.",
            ),
            DeclareLaunchArgument(
                "start_gazebo",
                default_value="true",
                description="Start Duri Gazebo before Nav2.",
            ),
            DeclareLaunchArgument(
                "start_nav2",
                default_value="true",
                description="Start map server and Nav2 navigation nodes.",
            ),
            DeclareLaunchArgument(
                "gui",
                default_value="true",
                description="Start Gazebo GUI.",
            ),
            DeclareLaunchArgument(
                "verbose",
                default_value="false",
                description="Print Gazebo debug logs.",
            ),
            DeclareLaunchArgument(
                "world",
                default_value=default_world,
                description="Gazebo world file.",
            ),
            DeclareLaunchArgument(
                "log_level",
                default_value="info",
                description="Nav2 log level.",
            ),
            gazebo_duri,
            nav2_after_gazebo,
        ]
    )
