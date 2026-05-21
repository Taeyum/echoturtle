# Duri Gazebo Run Guide

## 결론

- Duri는 `trashbot_description`의 `gazebo_duri.launch.py`로 Gazebo Classic에 spawn한다.
- 기본 visual은 housing 제거 STL인 `duri_visual_mesh_without_housing.stl`이다.
- full housing은 URDF를 바꾸지 않고 `mesh_file` launch argument만 바꿔 회귀 확인한다.
- `/cmd_vel` 검증 속도는 Mari와 동일하게 직진 `linear.x=0.12`, 회전 `angular.z=0.5`를 사용한다.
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

## without housing spawn

```bash
ros2 launch trashbot_description gazebo_duri.launch.py \
  gui:=true \
  pause:=false \
  verbose:=false
```

## full housing 회귀 확인

```bash
ros2 launch trashbot_description gazebo_duri.launch.py \
  gui:=true \
  pause:=false \
  verbose:=false \
  mesh_file:=package://trashbot_description/meshes/duri_visual_mesh.stl
```

## `/cmd_vel` smoke test

키보드 조종:

```bash
python3 src/trashbot_description/scripts/teleop_mari_keyboard.py \
  --cmd-vel-topic /cmd_vel \
  --linear-speed 0.12 \
  --angular-speed 0.5
```

전진:

```bash
ros2 topic pub --rate 10 /cmd_vel geometry_msgs/msg/Twist \
  "{linear: {x: 0.12}, angular: {z: 0.0}}"
```

회전:

```bash
ros2 topic pub --rate 10 /cmd_vel geometry_msgs/msg/Twist \
  "{linear: {x: 0.0}, angular: {z: 0.5}}"
```

정지:

```bash
ros2 topic pub --once /cmd_vel geometry_msgs/msg/Twist \
  "{linear: {x: 0.0}, angular: {z: 0.0}}"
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
- 기본 without housing variant가 spawn된다.
- full housing은 `mesh_file:=package://trashbot_description/meshes/duri_visual_mesh.stl`로 필요할 때 회귀 확인한다.
- `/cmd_vel`, `/odom`, `/joint_states`, `/tf`, `/tf_static`, `/imu/data`, camera image/depth/pointcloud topic이 보인다.
- TF tree가 `odom -> base_footprint -> base_link` 기준으로 끊기지 않는다.
