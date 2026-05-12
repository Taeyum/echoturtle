# Mari Remote Teleop Sensor Check

## Scope

- Jira: `S14P31C205-1258`
- Target: Mari Jetson on shared ROS 2 network
- Date: 2026-05-12
- ROS_DOMAIN_ID: `14`

This evidence records remote ROS 2 topic, sensor, and TF visibility from the laptop while the connected Jetson was confirmed to be Mari.

## Evidence

- `sensor_state/00_env.txt`: host and ROS environment
- `sensor_state/01_node_list.txt`: discovered ROS 2 nodes
- `sensor_state/02_topic_list.txt`: discovered ROS 2 topics
- `sensor_state/03_topic_info.txt`: core topic endpoint details
- `sensor_state/04_topic_samples.txt`: one-shot sensor samples
- `sensor_state/05_topic_hz.txt`: sensor publish rates
- `sensor_state/06_tf_echo.txt`: TF echo samples

## Result

Confirmed:

- D435i camera topics were visible over ROS 2 discovery.
- BNO08x `/imu/data` and `/imu/mag` were visible and publishing near 95-100 Hz.
- `/scan` was visible and publishing near 28 Hz.
- Mari filtered depth pointcloud topic endpoint was visible as `/mari/filtered_depth_points`.
- Static TF links were visible:
  - `base_footprint -> base_link`
  - `base_link -> camera_link`
  - `base_link -> imu_link`
- `base_link -> camera_link` showed camera pitch around 25 degrees.

Not confirmed in this run:

- `/cmd_vel` was not present.
- `/odom` was not present.
- `odom -> base_footprint` TF was not present.
- `/camera/camera/depth/color/points` had subscribers but no publisher endpoint.
- PointCloud2 rate was not measured successfully in this capture.

## Interpretation

This run is valid for Mari remote sensor and TF visibility. It is not a complete teleop or odometry validation because the motor bridge and odometry publisher were not active in the captured ROS graph.

Next validation step is to start the Mari motor/odom bridge, then capture `/cmd_vel`, `/odom`, and `odom -> base_footprint` before performing a low-speed teleop smoke test.
