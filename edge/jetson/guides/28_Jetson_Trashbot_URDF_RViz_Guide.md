# 28 Jetson Trashbot URDF RViz Guide

## 목적

- Sprint 3의 `로봇 모델링` 작업을 시작하기 위해 `trashbot_description` 모델을 Jetson에서 확인한다.
- 목표는 `Mari` 기준 `base_footprint`, `base_link`, `D435i`, `BNO08x`, GPS frame 구조가 RViz2에서 보이는지 확인하는 것이다.

## 현재 전제

- 패키지: `trashbot_description`
- ROS 2 workspace: `edge/jetson/ros2_ws`
- Mari 모델: `edge/jetson/ros2_ws/src/trashbot_description/urdf/mari.urdf.xacro`
- launch: `edge/jetson/ros2_ws/src/trashbot_description/launch/display.launch.py`
- RViz config: `edge/jetson/ros2_ws/src/trashbot_description/rviz/trashbot_model.rviz`

## 1. 필요한 ROS 패키지를 설치한다

이 단계는 xacro 렌더링, TF 발행, RViz2 표시를 위해 필요한 실행 패키지를 설치하는 단계다.

```bash
sudo apt update
sudo apt install -y \
  ros-humble-xacro \
  ros-humble-joint-state-publisher \
  ros-humble-joint-state-publisher-gui
```

왜 이 명령을 쓰는가:

- `xacro`가 없으면 `.urdf.xacro`를 실제 URDF로 렌더링할 수 없다.
- `joint_state_publisher_gui`는 이후 wheel/caster joint가 추가됐을 때 수동 확인에 쓸 수 있다.

## 2. description package를 build한다

이 단계는 `ros2 launch trashbot_description ...` 형태로 실행할 수 있게 패키지를 install space에 올리는 단계다.

```bash
cd ~/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_description
source install/setup.bash
```

왜 이 명령을 쓰는가:

- `FindPackageShare("trashbot_description")`가 launch 파일 안에서 패키지 경로를 찾을 수 있게 한다.
- `--symlink-install`을 쓰면 xacro나 rviz 파일을 수정한 뒤 rebuild 부담이 줄어든다.

## 3. xacro를 URDF로 렌더링해 문법을 확인한다

이 단계는 RViz를 띄우기 전에 모델 자체가 파싱되는지 확인하는 단계다.

```bash
xacro src/trashbot_description/urdf/mari.urdf.xacro > /tmp/mari.urdf
check_urdf /tmp/mari.urdf
```

기대 결과:

- `robot name is: mari`
- link 목록에 `base_footprint`, `base_link`, `chassis_link`, `camera_link`, `imu_link`, `gps_link`가 보임

## 4. RViz2에서 robot model을 확인한다

이 단계는 `robot_state_publisher`와 RViz2를 같이 띄워 TF tree와 robot model을 확인하는 단계다.

```bash
cd ~/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_description display.launch.py \
  model:=$(pwd)/src/trashbot_description/urdf/mari.urdf.xacro
```

Jetson 로컬 화면에서 `DISPLAY`가 비어 있으면 아래처럼 실행한다.

```bash
DISPLAY="${DISPLAY:-:1}" XAUTHORITY="${XAUTHORITY:-/run/user/1000/gdm/Xauthority}" \
ros2 launch trashbot_description display.launch.py \
  model:=$(pwd)/src/trashbot_description/urdf/mari.urdf.xacro
```

## 5. 확인할 것

- `base_footprint -> base_link`가 보이는지
- `chassis_link`에 Mari visual mesh가 표시되는지
- `camera_link`가 전방 상단에 있는지
- `imu_link`가 카메라 근처 상단에 있는지
- `gps_link`가 상단 뒤쪽에 있는지
- `camera_color_optical_frame`, `camera_depth_optical_frame`이 TF에 나타나는지

## 6. 지금 단계에서 인정할 한계

- RViz2는 TF와 visual mesh 확인용이다. 실제 물리 주행 검증은 Gazebo/Isaac Sim 또는 실기체 odom 단계에서 따로 진행한다.
- 현재 `camera_link`, `imu_link`, `gps_link` 위치는 Onshape에서 측정한 1차 값이다.
- Gazebo Classic에서는 `mari` entity 생성은 확인했지만 full visual mesh 표시 문제가 남아 있다.

## 7. 다음 단계

- RViz2에서 TF tree와 visual pose를 먼저 고정한다.
- Gazebo에서 visual mesh가 보이지 않는 원인을 분리한다.
- 주행 검증 단계에서는 단순 collision과 virtual wheel 기반 diff-drive 구성을 추가한다.
