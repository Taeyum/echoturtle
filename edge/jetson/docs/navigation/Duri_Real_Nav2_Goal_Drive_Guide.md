# Duri Real Nav2 Goal Drive Guide

## 결론

`S14P31C205-1260`의 목표는 Gazebo가 아니라 실제 로봇 센서 topic을 이용해 Nav2 goal 주행 전제 조건을 확인하는 것이다.

이번 기준은 다음처럼 분리한다.

- Jetson: 실제 센서/TF/odom/motor bridge 실행
- Laptop: Nav2 goal 송신과 topic/TF/evidence 확인
- Nav2: `trashbot_navigation/launch/duri_nav2_real_bringup.launch.py`
- Config: `trashbot_navigation/config/nav2_duri_real.yaml`

초기 smoke test는 RTAB-Map localization 없이 `map -> odom` 정적 TF와 empty map을 사용한다. RTAB-Map 또는 다른 localization이 `map -> odom`을 publish하는 단계에서는 `start_map_to_odom_tf:=false`로 꺼야 한다.

## Topic/TF 계약

실환경 Nav2가 기대하는 최소 입력은 아래와 같다.

| 항목 | Topic/TF | 설명 |
| --- | --- | --- |
| base TF | `base_footprint -> base_link -> camera_link` | URDF/robot_state_publisher 기준 로봇 TF |
| local odom | `/odom` | `nav_msgs/msg/Odometry`, `child_frame_id=base_footprint` |
| local TF | `odom -> base_footprint` | odom source가 publish |
| map TF | `map -> odom` | smoke test에서는 static TF, localization 단계에서는 RTAB-Map/EKF가 담당 |
| command | `/cmd_vel` | Nav2가 publish하고 motor bridge가 subscribe |
| map | `/map` | map_server가 publish하는 occupancy grid |

## Jetson 실행 순서

모든 터미널 공통:

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
```

### 1. 중복 프로세스 정리

```bash
pkill -INT -f 'robot_state_publisher|joint_state_publisher|encoder_ticks_to_wheel_odom|cmd_vel_to_motor.py|teleop_mari_keyboard.py|nav2|map_server|lifecycle_manager' || true
sleep 2
ros2 daemon stop
ros2 daemon start
```

### 2. Duri/Mari TF 실행

Duri 실물 URDF가 준비되기 전에는 Mari 기준 TF를 실험용으로 사용할 수 있다. 실제 Duri에 맞춘 URDF가 준비되면 `duri.urdf.xacro`로 교체한다.

```bash
ros2 launch trashbot_description display.launch.py \
  "model:=/home/jetson/S14P31C205/edge/jetson/ros2_ws/src/trashbot_description/urdf/duri.urdf.xacro camera_pitch:=0.436332" \
  use_rviz:=false
```

현재 실물 테스트가 Mari 섀시 기준이면 아래처럼 Mari 모델을 사용한다.

```bash
ros2 launch trashbot_description display.launch.py \
  "model:=/home/jetson/S14P31C205/edge/jetson/ros2_ws/src/trashbot_description/urdf/mari.urdf.xacro camera_pitch:=0.436332" \
  use_rviz:=false
```

### 3. encoder odom 실행

```bash
ros2 run trashbot_localization encoder_ticks_publisher.py --poll --rate 50
```

다른 터미널:

```bash
ros2 launch trashbot_localization mari_encoder_odom.launch.py \
  output_odom_topic:=/odom \
  publish_tf:=true
```

### 4. motor bridge 실행

처음은 낮은 속도로 시작한다.

```bash
sudo -E bash -lc '
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0

ros2 run trashbot_localization cmd_vel_to_motor.py \
  --ros-args \
  -p max_motor_speed:=0.20 \
  -p max_linear_speed_mps:=0.30 \
  -p max_angular_speed_radps:=0.8 \
  -p cmd_timeout_s:=0.4
'
```

## Laptop 확인

```bash
source /opt/ros/humble/setup.bash
export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0

ros2 topic list -t | sort | grep -E 'cmd_vel|encoder|odom|tf|map'
ros2 topic info /cmd_vel -v
ros2 topic echo /odom --once
timeout 5 ros2 run tf2_ros tf2_echo odom base_footprint
```

정상 기준:

- `/cmd_vel` subscriber가 1개 이상이다.
- `/odom`이 publish된다.
- `odom -> base_footprint` TF가 나온다.
- `base_footprint -> base_link`와 sensor frame TF가 나온다.

## Nav2 실행

노트북 또는 Jetson 중 ROS graph가 안정적인 곳에서 실행한다. GUI/RViz는 노트북 쪽이 편하다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0

ros2 launch trashbot_navigation duri_nav2_real_bringup.launch.py
```

RTAB-Map이나 다른 localization이 `map -> odom`을 이미 publish한다면:

```bash
ros2 launch trashbot_navigation duri_nav2_real_bringup.launch.py \
  start_map_to_odom_tf:=false
```

## RTAB-Map encoder odom 통합 실행

Jetson에서 카메라 topic과 `/motor/encoder_ticks`가 이미 발행 중이면, 노트북에서는 아래 launch 하나로 URDF TF, encoder odom, RTAB-Map을 같이 실행할 수 있다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0

ros2 launch trashbot_navigation real_rtabmap_encoder_odom_bringup.launch.py
```

이 launch는 다음을 한 번에 실행한다.

- `robot_state_publisher`: `base_footprint -> camera_link` 포함 URDF TF
- `joint_state_publisher`: 고정 joint 상태
- `encoder_ticks_to_wheel_odom`: `/motor/encoder_ticks -> /odom`
- `rtabmap_launch`: `visual_odometry:=false`, `odom_frame_id:=odom` 기준 RTAB-Map

RTAB-Map이 `map -> odom`을 publish하므로 Nav2와 같이 쓸 때는 `duri_nav2_real_bringup.launch.py start_map_to_odom_tf:=false`로 실행해야 한다.

## Goal smoke test

먼저 아주 가까운 목표를 사용한다.

```bash
ros2 action send_goal /navigate_to_pose nav2_msgs/action/NavigateToPose "
pose:
  header:
    frame_id: map
  pose:
    position:
      x: 0.4
      y: 0.0
      z: 0.0
    orientation:
      w: 1.0
" --feedback
```

정지 명령:

```bash
ros2 topic pub --once /cmd_vel geometry_msgs/msg/Twist '{}'
```

## 증빙 저장

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205
source /opt/ros/humble/setup.bash
source edge/jetson/ros2_ws/install/setup.bash
export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0

OUT=edge/jetson/assets/$(date +%F)_duri_real_nav2_goal_drive
mkdir -p "$OUT"

ros2 topic list -t | sort > "$OUT/topic_list.txt"
ros2 node list | sort > "$OUT/node_list.txt"
ros2 topic echo /odom --once > "$OUT/odom_once.txt"
ros2 topic info /cmd_vel -v > "$OUT/cmd_vel_info.txt"
timeout 5 ros2 run tf2_ros tf2_echo odom base_footprint > "$OUT/odom_to_base_footprint_tf.txt"
timeout 5 ros2 run tf2_ros tf2_echo map base_footprint > "$OUT/map_to_base_footprint_tf.txt"
ros2 lifecycle nodes > "$OUT/lifecycle_nodes.txt"
```

## 실패 시 먼저 볼 것

1. `/cmd_vel` subscriber가 0이면 motor bridge가 안 떠 있는 것이다.
2. `map -> odom`과 `odom -> base_footprint` 중 하나가 없으면 Nav2가 goal을 처리하지 못한다.
3. `/odom` yaw가 직진 중 크게 틀어지면 encoder/track width 보정이 먼저다.
4. 실제 localization이 없으면 empty map + static `map -> odom`은 작은 smoke test에만 적합하다.
5. 실내 장애물 회피까지 보려면 local costmap obstacle layer와 depth/scan 입력을 별도로 연결해야 한다.

## 실물 RViz 목표 이동 터미널 세트

목표 클릭 테스트는 터미널을 분리해서 보는 편이 좋다.

### Laptop 터미널 1: RViz 실행

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0

./src/trashbot_navigation/scripts/run_laptop_rviz_monitor.sh --restart
```

### Laptop 터미널 2: 목표/경로/속도 확인

RViz에서 목표를 찍기 전에 아래 명령을 먼저 실행한다. 명령이 20초 동안 떠 있는 동안 RViz에서 `2D Goal Pose`를 찍으면 된다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0

./src/trashbot_navigation/scripts/check_laptop_nav2_goal_topics.sh --watch 20
```

판정 기준:

- `/goal_pose`가 찍히면 RViz 목표 클릭은 들어간 것이다.
- `/plan`이 찍히면 global planner는 경로를 만든 것이다.
- `/cmd_vel_nav`가 없으면 controller_server가 경로 추종 명령을 못 내는 것이다.
- `/cmd_vel_nav`는 있는데 `/cmd_vel`이 없으면 velocity_smoother 쪽 문제다.
- `/cmd_vel`이 나오는데 안 움직이면 motor bridge 또는 모터 전원/드라이버 쪽 문제다.

### Jetson 터미널: Nav2만 재시작

목표는 들어가는데 `/cmd_vel_nav`가 계속 0이면 Nav2 controller가 stuck 상태일 수 있다. 이때는 Jetson에서 Nav2만 재시작한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0

pkill -INT -f '[c]ontroller_server|[p]lanner_server|[b]t_navigator|[v]elocity_smoother|[b]ehavior_server|[w]aypoint_follower|[s]moother_server|[l]ifecycle_manager_navigation|[n]avigation_launch.py' || true
sleep 3
pkill -9 -f '[c]ontroller_server|[p]lanner_server|[b]t_navigator|[v]elocity_smoother|[b]ehavior_server|[w]aypoint_follower|[s]moother_server|[l]ifecycle_manager_navigation|[n]avigation_launch.py' || true
sleep 1

PARAM=/home/jetson/S14P31C205/edge/jetson/ros2_ws/src/trashbot_navigation/config/nav2_duri_real.yaml
ros2 launch nav2_bringup navigation_launch.py \
  use_sim_time:=false \
  autostart:=true \
  params_file:="$PARAM" \
  use_composition:=False \
  use_respawn:=False \
  log_level:=info
```
