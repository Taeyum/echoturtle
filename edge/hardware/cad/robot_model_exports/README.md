# Robot Model Exports

## Purpose

This directory stores exported robot model files and visual evidence used for
URDF, RViz2, and Gazebo checks.

## Contents

- `Mari.step`: Mari source CAD export.
- `mari_visual_mesh.stl`: Mari visual mesh used by `trashbot_description`.
- `mari_view/`: Mari Onshape/RViz2 view captures and TF evidence.
- `mari_gazebo/`: Mari Gazebo Classic spawn and sensor-topic evidence.
- `duri_view/`: Duri CAD view captures.
- `onshape_urdf_exports/`: Onshape URDF export archives.

## Notes

- Keep CAD source/export artifacts separate from ROS2 package files.
- Use `edge/jetson/ros2_ws/src/trashbot_description/meshes/` for runtime meshes.
- Use this directory for documentation evidence and CAD traceability.
