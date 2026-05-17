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
    start_map_to_odom_tf = LaunchConfiguration("start_map_to_odom_tf")
    start_map_server = LaunchConfiguration("start_map_server")
    start_nav2 = LaunchConfiguration("start_nav2")
    log_level = LaunchConfiguration("log_level")

    default_params_file = PathJoinSubstitution(
        [FindPackageShare("trashbot_navigation"), "config", "nav2_duri_real.yaml"]
    )
    default_map = PathJoinSubstitution(
        [FindPackageShare("trashbot_navigation"), "maps", "duri_nav2_empty.yaml"]
    )

    map_to_odom_static_tf = Node(
        package="tf2_ros",
        executable="static_transform_publisher",
        name="map_to_odom_static_tf",
        output="screen",
        condition=IfCondition(start_map_to_odom_tf),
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
        condition=IfCondition(start_map_server),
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
        condition=IfCondition(start_map_server),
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

    nav2_after_tf = TimerAction(
        period=2.0,
        actions=[
            map_server,
            map_lifecycle_manager,
            navigation_launch,
        ],
    )

    return LaunchDescription(
        [
            DeclareLaunchArgument(
                "use_sim_time",
                default_value="false",
                description="Use wall time for the real robot.",
            ),
            DeclareLaunchArgument(
                "autostart",
                default_value="true",
                description="Automatically activate Nav2 lifecycle nodes.",
            ),
            DeclareLaunchArgument(
                "params_file",
                default_value=default_params_file,
                description="Real-robot Nav2 parameter YAML.",
            ),
            DeclareLaunchArgument(
                "map",
                default_value=default_map,
                description="Static map YAML. Defaults to an empty smoke-test map.",
            ),
            DeclareLaunchArgument(
                "start_map_to_odom_tf",
                default_value="true",
                description=(
                    "Publish a static map -> odom TF for odom-only smoke tests. "
                    "Disable when RTAB-Map/localization already owns map -> odom."
                ),
            ),
            DeclareLaunchArgument(
                "start_map_server",
                default_value="true",
                description="Start map server and its lifecycle manager.",
            ),
            DeclareLaunchArgument(
                "start_nav2",
                default_value="true",
                description="Start Nav2 navigation nodes without Gazebo.",
            ),
            DeclareLaunchArgument(
                "log_level",
                default_value="info",
                description="Nav2 log level.",
            ),
            map_to_odom_static_tf,
            nav2_after_tf,
        ]
    )
