# Mari/Duri Multi Gazebo Run Guide

## 결론

- Mari와 Duri는 `gazebo_mari_duri_realsense_light.launch.py`로 동시에 spawn한다.
- Mari는 기본 topic/TF를 사용하고, Duri는 `/duri` topic prefix와 `duri/` TF frame prefix를 사용한다.
- 기본 visual은 두 로봇 모두 without-housing STL이다.
- 하우징 포함 visual 검증은 `mari_mesh_file`, `duri_mesh_file` launch argument로 full-housing STL을 지정한다.
- 동시 실행 검증의 핵심은 spawn 성공, topic 분리, TF 분리, `/cmd_vel` 영향 범위 확인이다.

## 준비

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash

colcon build --symlink-install --packages-select trashbot_description \
  --allow-overriding trashbot_description

source install/setup.bash
```

## 동시 Gazebo 실행

GUI 없이 검증할 때:

```bash
ros2 launch trashbot_description gazebo_mari_duri_realsense_light.launch.py \
  gui:=false \
  verbose:=false
```

GUI에서 spawn 위치를 눈으로 볼 때:

```bash
ros2 launch trashbot_description gazebo_mari_duri_realsense_light.launch.py \
  gui:=true \
  verbose:=false
```

하우징 포함 STL로 검증할 때:

```bash
ros2 launch trashbot_description gazebo_mari_duri_realsense_light.launch.py \
  gui:=true \
  verbose:=false \
  mari_mesh_file:=package://trashbot_description/meshes/mari_visual_mesh.stl \
  duri_mesh_file:=package://trashbot_description/meshes/duri_visual_mesh.stl
```

하우징 포함 STL을 headless로 검증할 때:

```bash
ros2 launch trashbot_description gazebo_mari_duri_realsense_light.launch.py \
  gui:=false \
  verbose:=false \
  mari_mesh_file:=package://trashbot_description/meshes/mari_visual_mesh.stl \
  duri_mesh_file:=package://trashbot_description/meshes/duri_visual_mesh.stl
```

기본 spawn offset:

```text
Mari: y = 0.45
Duri: y = -0.45
```

## Topic 분리 확인

```bash
ros2 topic list -t | sort
```

정상 기준:

```text
/cmd_vel
/odom
/camera/camera/color/image_raw
/duri/cmd_vel
/duri/odom
/duri/camera/camera/color/image_raw
```

## TF 분리 확인

```bash
ros2 run tf2_tools view_frames -o \
  /home/ssafy/my_ws/git_lab/S14P31C205/edge/hardware/cad/robot_model_exports/mari_duri_gazebo/05_mari_duri_tf_tree_multi_gazebo
```

정상 기준:

```text
odom -> base_footprint
duri/odom -> duri/base_footprint
```

## cmd_vel 분리 확인

Mari만 전진:

```bash
timeout 2s ros2 topic pub --rate 10 /cmd_vel geometry_msgs/msg/Twist \
  "{linear: {x: 0.12}, angular: {z: 0.0}}" || true

ros2 topic pub --once /cmd_vel geometry_msgs/msg/Twist \
  "{linear: {x: 0.0}, angular: {z: 0.0}}"
```

Duri만 전진:

```bash
timeout 2s ros2 topic pub --rate 10 /duri/cmd_vel geometry_msgs/msg/Twist \
  "{linear: {x: 0.12}, angular: {z: 0.0}}" || true

ros2 topic pub --once /duri/cmd_vel geometry_msgs/msg/Twist \
  "{linear: {x: 0.0}, angular: {z: 0.0}}"
```

정상 기준:

- `/cmd_vel`은 Mari `/odom`만 의미 있게 변경한다.
- `/duri/cmd_vel`은 Duri `/duri/odom`만 의미 있게 변경한다.
- 두 로봇의 camera/IMU topic이 서로 다른 namespace로 보인다.

## 증빙 저장 위치

```text
edge/hardware/cad/robot_model_exports/mari_duri_gazebo/
```
