# Mari Gazebo 실행 가이드

## 결론

- Mari를 Gazebo Classic에 띄울 때는 `trashbot_description` 패키지의 `gazebo_mari.launch.py`를 실행한다.
- 기본 visual은 housing 제거 STL인 `mari_visual_mesh_without_housing.stl`이다.
- debug-box visual은 `use_mesh_visual:=false`로 필요할 때만 켠다.
- 키보드 조종은 Gazebo 창이 아니라 `teleop_mari_keyboard.py`를 실행한 터미널에서 입력한다.
- 직진/회전 기준 속도는 Mari 기본값인 `linear.x=0.12`, `angular.z=0.5`를 사용한다.
- Gazebo 기준선의 목적은 실제 로봇 투입 전에 `/cmd_vel -> /odom -> TF -> RGB-D/IMU topic -> RTAB-Map` 흐름을 분리 검증하는 것이다.

## 용어

- `Gazebo`: 로봇의 움직임과 센서 출력을 가상으로 만들어 주는 시뮬레이터다.
- `Topic`: ROS2 노드들이 데이터를 주고받는 이름 붙은 통신 채널이다.
- `TF`: `base_link`, `camera_link` 같은 좌표계 사이의 위치와 방향 관계다.
- `Teleop`: 키보드나 조이스틱으로 `/cmd_vel` 이동 명령을 보내는 방식이다.

## 0. 기본 준비

모든 명령은 GitLab ROS2 workspace 기준으로 실행한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash

colcon build --symlink-install --packages-select trashbot_description
source install/setup.bash
```

필요 패키지가 없다면 먼저 설치한다. 전체 ROS2 workspace 의존성 기준은
`jetson/ros2_ws/README.md`를 같이 본다.

```bash
sudo apt update
sudo apt install -y \
  ros-humble-xacro \
  ros-humble-rtabmap-launch \
  ros-humble-rtabmap-msgs \
  ros-humble-rqt-image-view
```

현재 Jetson arm64 Humble apt 저장소에서는 Gazebo Classic용
`ros-humble-gazebo-ros-pkgs`, `ros-humble-gazebo-plugins` 패키지가 잡히지
않았다. 이 가이드는 `gazebo_ros` 패키지가 준비된 환경에서만 Gazebo Classic
구간을 실행한다.

## 1. Gazebo 실행

Housing 제거 STL visual이 기본값이다.

```bash
ros2 launch trashbot_description gazebo_mari.launch.py
```

Debug box visual이 필요할 때:

```bash
ros2 launch trashbot_description gazebo_mari.launch.py use_mesh_visual:=false
```

Full housing STL을 회귀 확인할 때:

```bash
ros2 launch trashbot_description gazebo_mari.launch.py \
  mesh_file:=package://trashbot_description/meshes/mari_visual_mesh.stl
```

카메라 테스트 world 실행:

```bash
ros2 launch trashbot_description gazebo_mari.launch.py \
  world:=$(pwd)/src/trashbot_description/worlds/mari_camera_test.world
```

증빙 이미지는 아래 경로에 보관한다.

- `edge/hardware/cad/robot_model_exports/mari_gazebo/01_mari_gazebo_debug_box_visual_baseline.png`
- `edge/hardware/cad/robot_model_exports/mari_gazebo/02_mari_gazebo_full_stl_visual_success.png`
- `edge/hardware/cad/robot_model_exports/mari_gazebo/03_mari_gazebo_without_housing_visual_success.png`

## 2. 키보드 조종

Gazebo를 켠 상태에서 새 터미널을 연다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

python3 src/trashbot_description/scripts/teleop_mari_keyboard.py
```

명시적으로 Mari 기준 속도를 고정할 때:

```bash
python3 src/trashbot_description/scripts/teleop_mari_keyboard.py \
  --linear-speed 0.12 \
  --angular-speed 0.5
```

부드러운 움직임이 필요하면 publish rate를 높이고 가속도를 낮춘다.

```bash
python3 src/trashbot_description/scripts/teleop_mari_keyboard.py \
  --rate 60 \
  --linear-accel 0.15 \
  --angular-accel 0.45 \
  --key-timeout 1.2
```

기본 조작:

```text
w / up        전진
s / down      후진
a / left      왼쪽 회전
d / right     오른쪽 회전
q, e          전진하며 좌/우 회전
z, c          후진하며 우/좌 회전
space, x, k   정지
r / f         직선 속도 증가/감소
t / g         각속도 증가/감소
h             도움말
Ctrl-C, Esc   정지 후 종료
```

## 3. 센서 Topic 확인

Gazebo가 켜진 상태에서 새 터미널을 연다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

python3 src/trashbot_description/scripts/check_mari_gazebo_sensor_topics.py
```

정상 기준:

```text
/odom
/imu/data
/camera/camera/color/image_raw
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/color/camera_info
/camera/camera/aligned_depth_to_color/camera_info
```

수동 확인:

```bash
ros2 topic list | grep -E 'odom|imu|camera|cmd_vel|tf|clock'
ros2 topic echo /odom --once
ros2 topic echo /imu/data --once
ros2 topic hz /camera/camera/color/image_raw
ros2 topic hz /camera/camera/aligned_depth_to_color/image_raw
```

## 4. 카메라 화면 확인

```bash
ros2 run rqt_image_view rqt_image_view
```

RGB topic:

```text
/camera/camera/color/image_raw
```

Depth topic:

```text
/camera/camera/aligned_depth_to_color/image_raw
```

RViz2로 보려면 `Fixed Frame`을 `camera_color_optical_frame`으로 두고 Image display를 추가한다.

## 5. RTAB-Map 실행

Gazebo와 teleop이 켜진 상태에서 새 터미널을 연다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_description mari_rtabmap.launch.py
```

처리 주기만 낮춰 비교할 때:

```bash
ros2 launch trashbot_description mari_rtabmap.launch.py detection_rate:=3
```

RTAB-Map topic 확인:

```bash
python3 src/trashbot_description/scripts/check_mari_rtabmap_topics.py
```

통계를 더 많이 볼 때:

```bash
python3 src/trashbot_description/scripts/check_mari_rtabmap_topics.py --all-stats --max-stats 80
```

## 6. TF 확인

```bash
ros2 run tf2_ros tf2_echo odom base_footprint
ros2 run tf2_ros tf2_echo base_footprint base_link
ros2 run tf2_ros tf2_echo base_link camera_link
ros2 run tf2_ros tf2_echo base_link camera_color_optical_frame
```

## 7. `/cmd_vel` 직접 publish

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

## 8. 다음 단계

- 실제 encoder topic이 생기면 `/wheel/odometry` 변환 패키지는 별도 위치추정 브랜치에서 정리한다.
- Nav2 연결 전에는 `odom -> base_footprint -> base_link -> camera_link/imu_link` TF가 끊기지 않는지 먼저 확인한다.
- RTAB-Map이 불안정하면 Gazebo FPS, camera FPS, CPU/GPU 부하, `Rtabmap/DetectionRate`를 같이 본다.
