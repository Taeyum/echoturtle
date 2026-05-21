# Trashbot 로봇 Description 패키지

## 목적

이 패키지는 쓰레기 수거 로봇의 초안 `URDF/xacro` 모델을 담는다. Sprint 3의
로봇 모델링 작업은 이 패키지를 출발점으로 삼는다.

- link/joint 구조 초안
- `base_link`, wheel, `D435i`, GPS, IMU frame
- `robot_state_publisher`와 RViz2 표시 확인

## 현재 주요 모델

- [`urdf/trashbot.urdf.xacro`](./urdf/trashbot.urdf.xacro)
- [`urdf/mari.urdf.xacro`](./urdf/mari.urdf.xacro)
- [`urdf/duri.urdf.xacro`](./urdf/duri.urdf.xacro)

실제 chassis 측정값이 확정되기 전까지 일부 치수는 placeholder다. 먼저 frame
이름을 안정적으로 유지하고, 숫자 offset은 나중에 갱신한다.

`mari.urdf.xacro`는 현재 아래 측정/export chassis bounds를 사용한다.

```text
base_length = 0.1776 m
base_width  = 0.1580 m
base_height = 0.0504 m
base_link_z = 0.0252 m
```

현재 Mari 상태:

- `mari.urdf.xacro`는 `xacro`로 렌더링된다.
- `check_urdf`는 렌더링된 URDF를 파싱한다.
- visual mesh yaw/z-offset 보정 뒤 RViz2에서 Mari visual mesh와 sensor frame이 표시된다.
- TF tree는 `base_footprint -> base_link -> chassis_link/camera_link/imu_link/gps_link` 구조로 확인됐다.
- `scripts/test_mari_moving_tf.py`는 `map -> odom -> base_footprint`와 `/odom`을 발행해 움직임 확인을 할 수 있다.
- Gazebo Classic launch 파일은 Mari/Duri housing 제거 STL spawn 확인용으로 포함되어 있다.
- `gazebo_mari_duri_realsense_light.launch.py`는 Mari/Duri 동시 spawn과 topic/TF 분리 확인용으로 포함되어 있다.
- Gazebo sensor plugin은 시뮬레이션 `/odom`, `/imu/data`, RGB image, depth image, camera info topic을 발행한다.
- `mari_rtabmap.launch.py`는 Mari Gazebo RGB-D baseline용 `rtabmap_launch` wrapper다.

최신 Mari/Duri visual asset은 별도로 추적한다.

- `edge/hardware/cad/robot_model_exports/Mari.step`
- `edge/hardware/cad/robot_model_exports/onshape_urdf_exports/`
- `trashbot_description/meshes/mari_visual_mesh.stl`
- `trashbot_description/meshes/mari_visual_mesh_without_housing.stl`
- `trashbot_description/meshes/duri_visual_mesh.stl`
- `trashbot_description/meshes/duri_visual_mesh_without_housing.stl`

## 프레임 초안

- `base_footprint`: 로봇의 지면 투영 frame
- `base_link`: 본체 기준 frame
- `left_wheel_link`, `right_wheel_link`: differential drive wheel frame
- `front_caster_link`: 보조 caster placeholder
- `camera_link`: D435i body frame
- `camera_color_optical_frame`: D435i color optical frame
- `camera_depth_optical_frame`: D435i depth optical frame
- `imu_link`: 외부 BNO08x frame
- `gps_link`: GPS 안테나/수신기 placeholder frame

## 빌드

아래 명령을 실행하기 전에 [`../../README.md`](../../README.md)의 workspace
의존성을 먼저 설치한다.

Jetson ROS2 workspace에서 빌드한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_description
source install/setup.bash
```

## 확인

xacro를 렌더링하고 frame tree를 확인한다.

```bash
xacro src/trashbot_description/urdf/mari.urdf.xacro > /tmp/mari.urdf
check_urdf /tmp/mari.urdf
```

RViz2를 연다.

```bash
ros2 launch trashbot_description display.launch.py
```

RViz2에서 Mari 모델을 연다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_description display.launch.py \
  model:=$(pwd)/src/trashbot_description/urdf/mari.urdf.xacro
```

터미널이 local display를 알지 못하면 아래처럼 실행한다.

```bash
DISPLAY="${DISPLAY:-:1}" XAUTHORITY="${XAUTHORITY:-/run/user/1000/gdm/Xauthority}" \
ros2 launch trashbot_description display.launch.py
```

display 변수를 명시한 Mari 실행 예시는 아래와 같다.

```bash
DISPLAY="${DISPLAY:-:1}" XAUTHORITY="${XAUTHORITY:-/run/user/1000/gdm/Xauthority}" \
ros2 launch trashbot_description display.launch.py \
  model:=$(pwd)/src/trashbot_description/urdf/mari.urdf.xacro
```

현재 TF tree를 확인한다.

```bash
ros2 run tf2_tools view_frames
```

간단한 RViz2 motion check를 실행한다.

```bash
python3 src/trashbot_description/scripts/test_mari_moving_tf.py
```

motion check를 볼 때 RViz2는 아래처럼 설정한다.

```text
Global Options > Fixed Frame = map
Views > Current View > Target Frame = map
```

스크립트는 아래를 발행한다.

```text
map -> odom -> base_footprint -> base_link
/odom
```

`/cmd_vel` 기반 odom check를 실행한다.

```bash
python3 src/trashbot_description/scripts/test_mari_cmd_vel_odom.py
```

다른 터미널에서 전진 명령을 발행한다.

```bash
source /opt/ros/humble/setup.bash
ros2 topic pub --rate 10 /cmd_vel geometry_msgs/msg/Twist \
  "{linear: {x: 0.12}, angular: {z: 0.0}}"
```

회전 명령:

```bash
source /opt/ros/humble/setup.bash
ros2 topic pub --rate 10 /cmd_vel geometry_msgs/msg/Twist \
  "{linear: {x: 0.0}, angular: {z: 0.5}}"
```

이 테스트는 `/cmd_vel`을 subscribe하고 단순 2D pose를 적분한 뒤 `/odom`과
`odom -> base_footprint`를 발행한다.

## 다음 수정

- 기본 Gazebo visual은 housing 제거 STL이다. debug box는 `use_mesh_visual:=false`로 필요할 때만 확인한다.
- Gazebo에서 `/cmd_vel -> /odom -> odom -> base_footprint` 흐름을 검증한다.
- RTAB-Map을 연결하기 전에 시뮬레이션 sensor topic을 확인한다.
- 전체 tracked-vehicle dynamics는 단순화하고, Gazebo baseline은 주로 TF, topic, VSLAM 통합 확인에 사용한다.

## Gazebo 기준선

기본 housing 제거 STL visual로 Gazebo Classic에 Mari를 띄운다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_description
source install/setup.bash

ros2 launch trashbot_description gazebo_mari.launch.py
```

debug-box visual을 확인할 때만 아래처럼 실행한다.

```bash
ros2 launch trashbot_description gazebo_mari.launch.py use_mesh_visual:=false
```

다른 터미널에서 keyboard teleop을 실행한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

python3 src/trashbot_description/scripts/teleop_mari_keyboard.py
```

Gazebo sensor topic을 확인한다.

```bash
python3 src/trashbot_description/scripts/check_mari_gazebo_sensor_topics.py
```

Gazebo가 camera topic을 발행한 뒤 Mari RTAB-Map wrapper를 시작한다.

```bash
ros2 launch trashbot_description mari_rtabmap.launch.py
```
