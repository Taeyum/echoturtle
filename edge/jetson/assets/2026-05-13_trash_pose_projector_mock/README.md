# Trash Pose Projector Mock Evidence

## Scope

This evidence verifies the first mock trash pose projection path for `S14P31C205-1282`.

The checked scope includes both the live detection marker and the first locked trash landmark marker in the `map` frame.

```text
mock camera-frame trash point
-> map-frame projection
-> /trash/map_point
-> /trash/markers
-> optional /trash/locked_point
-> optional /trash/locked_markers
-> RViz marker display
```

## Visual Evidence

- `01_gazebo_mari_after_teleop_mock_trash_front.png`
  - Gazebo view after manual teleop.
  - The mock trash marker is shown in front of Mari.
- `02_rviz_mock_trash_marker_on_rtabmap_after_teleop.png`
  - RViz view with RTAB-Map point cloud/path and `/trash/markers`.
  - The orange sphere marker is displayed in the `map` frame.
- `03_rviz_locked_trash_marker_on_rtabmap_after_teleop.png`
  - RViz view with RTAB-Map point cloud and `/trash/locked_markers`.
  - The cyan sphere marker is displayed as the first locked trash landmark in the `map` frame.

## Topic Evidence

- `trash_map_point_after_teleop.txt`
  - `/trash/map_point` sample.
  - Expected `header.frame_id`: `map`.
- `trash_marker_after_teleop.txt`
  - `/trash/markers` sample.
  - Expected marker namespace: `trash_mock`.
- `trash_locked_point_after_teleop.txt`
  - `/trash/locked_point` sample when `lock_first_detection:=true`.
  - This should stay fixed in the `map` frame after the first successful projection.
- `trash_locked_marker_after_teleop.txt`
  - `/trash/locked_markers` sample when `lock_first_detection:=true`.
  - Expected marker namespace: `trash_locked_mock`.
- `map_to_camera_after_teleop.txt`
  - `map -> camera_color_optical_frame` TF sample.
- `topic_list_after_teleop.txt`
  - ROS 2 topic list after teleop and marker projection.
- `node_list_after_teleop.txt`
  - ROS 2 node list after teleop and marker projection.

## Current Interpretation

The default mock node publishes a live detection marker. The marker is recomputed from the current camera pose, so it moves with the robot.

Use `lock_first_detection:=true` to verify the first locked trash landmark mode. In that mode, the live marker can keep moving with the camera, while the locked marker remains at the first projected `map` position.
