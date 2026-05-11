# Duri Gazebo Run Guide

## 결론

- Duri는 `trashbot_description`의 `gazebo_duri.launch.py`로 Gazebo Classic에 spawn한다.
- full housing과 without housing은 URDF를 바꾸지 않고 `mesh_file` launch argument만 바꿔 검증한다.
- 증빙 자료는 `edge/hardware/cad/robot_model_exports/duri_gazebo/`에 보관한다.

## 준비

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash

colcon build --symlink-install --packages-select trashbot_description \
  --allow-overriding trashbot_description

source install/setup.bash
```

개발 PC에서 검증할 때는 workspace 경로만 실제 checkout 위치로 바꾼다.

## full housing spawn

```bash
ros2 launch trashbot_description gazebo_duri.launch.py \
  gui:=true \
  pause:=false \
  verbose:=false \
  use_mesh_visual:=true \
  mesh_file:=package://trashbot_description/meshes/duri_visual_mesh.stl
```

## without housing spawn

```bash
ros2 launch trashbot_description gazebo_duri.launch.py \
  gui:=true \
  pause:=false \
  verbose:=false \
  use_mesh_visual:=true \
  mesh_file:=package://trashbot_description/meshes/duri_visual_mesh_without_housing.stl
```

## topic list 저장

```bash
EVID=/home/jetson/S14P31C205/edge/hardware/cad/robot_model_exports/duri_gazebo
mkdir -p "$EVID"

ros2 topic list -t | sort > "$EVID/06_duri_ros2_topic_list_gazebo_spawn_check.txt"
```

## TF tree 저장

```bash
EVID=/home/jetson/S14P31C205/edge/hardware/cad/robot_model_exports/duri_gazebo
mkdir -p "$EVID"

ros2 run tf2_tools view_frames -o "$EVID/07_duri_tf_tree_gazebo_spawn_check"
```

`view_frames`의 `-o`에는 `.pdf` 확장자를 붙이지 않는다. 실행하면 `.pdf`와 `.gv`가 함께 생성된다.

## 정상 판정 기준

- Gazebo GUI에서 Duri mesh가 보인다.
- full housing과 without housing variant가 모두 spawn된다.
- `/cmd_vel`, `/odom`, `/joint_states`, `/tf`, `/tf_static`, `/imu/data`, camera image/depth/pointcloud topic이 보인다.
- TF tree가 `odom -> base_footprint -> base_link` 기준으로 끊기지 않는다.

