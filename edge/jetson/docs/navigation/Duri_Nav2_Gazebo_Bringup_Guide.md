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

## Goal Smoke Test

`S14P31C205-1254` 기준으로는 RViz 클릭 대신 action goal을 직접 보내서 텍스트 증빙을 남긴다.

```bash
ros2 action send_goal /navigate_to_pose nav2_msgs/action/NavigateToPose \
  "{pose: {header: {frame_id: 'map'}, pose: {position: {x: 0.6, y: 0.0, z: 0.0}, orientation: {w: 1.0}}}}" \
  --feedback
```

성공 기준:

- action 결과가 `Goal finished with status: SUCCEEDED`로 끝난다.
- `/cmd_vel` 또는 `/cmd_vel_nav`에 0이 아닌 속도 명령이 기록된다.
- `/odom` pose가 goal 전후로 변한다.
- Nav2 lifecycle node가 테스트 후에도 `active [3]` 상태를 유지한다.

증빙 위치:

```text
edge/jetson/assets/2026-05-11_duri_nav2_goal_smoke_test/
```

이번 테스트에서는 goal `x=0.6`에 대해 odom이 `x ~= 0.0`에서 `x ~= 0.404m`로 변했고, `xy_goal_tolerance: 0.20` 범위 안에 들어와 성공 처리됐다.

## 현재 제한

- 이 bringup은 goal 주행 성공 판정용이 아니라 Nav2 stack 연결 smoke test다.
- `map -> odom`은 아직 AMCL/RTAB-Map localization 결과가 아니라 정적 TF다.
- obstacle layer는 아직 D435i point cloud와 연결하지 않았다.
- Duri footprint/costmap 값은 첫 연결용 보수값이며, goal 주행 Task에서 조정해야 한다.

## 다음 단계

- goal 주행 품질을 높이려면 RViz에서 더 긴 목표를 반복 입력해 controller velocity, robot radius, map 크기, planner tolerance를 순서대로 조정한다.
- 이후 실제 장애물 회피 검증에서는 D435i point cloud 기반 obstacle layer 연결을 추가한다.
