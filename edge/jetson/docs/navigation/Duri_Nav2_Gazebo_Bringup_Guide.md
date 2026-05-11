# Duri Nav2 Gazebo Bringup Guide

## 결론

- `S14P31C205-1253` 기준 Duri 단일 Gazebo에서 Nav2 bringup을 시작하는 최소 패키지는 `trashbot_navigation`이다.
- 첫 검증은 multi-robot namespace가 아니라 prefix 없는 단일 Duri 기준으로 진행한다.
- 현재 launch는 Gazebo Duri, `map -> odom` 정적 TF, map server, Nav2 navigation stack을 함께 띄운다.
- smoke map은 장애물 없는 작은 정적 map이며, goal 주행 품질 검증이 아니라 TF/topic/lifecycle 연결 확인용이다.

## 준비

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash

colcon build --symlink-install \
  --packages-select trashbot_description trashbot_localization trashbot_navigation \
  --allow-overriding trashbot_description trashbot_localization trashbot_navigation

source install/setup.bash
```

## Duri Nav2 Bringup 실행

GUI 없이 연결만 확인할 때:

```bash
ros2 launch trashbot_navigation duri_nav2_bringup.launch.py \
  gui:=false \
  verbose:=false
```

Gazebo 화면을 같이 볼 때:

```bash
ros2 launch trashbot_navigation duri_nav2_bringup.launch.py \
  gui:=true \
  verbose:=false
```

## 확인 명령

topic 확인:

```bash
ros2 topic list -t | sort | grep -E 'cmd_vel|odom|map|costmap|plan|tf|camera|imu'
```

Nav2 node 확인:

```bash
ros2 node list | sort | grep -E 'map_server|planner|controller|bt_navigator|waypoint|velocity|lifecycle'
```

lifecycle 상태 확인:

```bash
ros2 lifecycle get /map_server
ros2 lifecycle get /controller_server
ros2 lifecycle get /planner_server
ros2 lifecycle get /bt_navigator
```

TF 확인:

```bash
ros2 run tf2_ros tf2_echo map odom
ros2 run tf2_ros tf2_echo odom base_footprint
```

## 정상 기준

```text
map -> odom
odom -> base_footprint
base_footprint -> base_link

/cmd_vel
/cmd_vel_nav
/odom
/map
/plan
/local_costmap/costmap
/global_costmap/costmap
```

## 현재 제한

- 이 bringup은 goal 주행 성공 판정용이 아니라 Nav2 stack 연결 smoke test다.
- `map -> odom`은 아직 AMCL/RTAB-Map localization 결과가 아니라 정적 TF다.
- obstacle layer는 아직 D435i point cloud와 연결하지 않았다.
- Duri footprint/costmap 값은 첫 연결용 보수값이며, goal 주행 Task에서 조정해야 한다.

## 다음 단계

- `S14P31C205-1254`에서 RViz goal 또는 action goal을 넣어 `/cmd_vel` 발행과 `/odom` 변화를 확인한다.
- goal 주행이 불안정하면 controller velocity, robot radius, map 크기, planner tolerance를 순서대로 조정한다.
