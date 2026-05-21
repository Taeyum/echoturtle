# 2026-05-11 Duri Nav2 Bringup Evidence

## 결론

- `trashbot_navigation`의 Duri 단일 Gazebo Nav2 bringup이 headless 실행에서 기동됐다.
- Duri Gazebo는 `/cmd_vel`, `/odom`, `/camera/...`, `/imu/data`를 publish했다.
- Nav2 lifecycle node는 `map_server`, `controller_server`, `planner_server`, `smoother_server`, `behavior_server`, `bt_navigator`, `waypoint_follower`, `velocity_smoother` 모두 `active [3]` 상태로 확인됐다.
- TF는 `map -> odom -> base_footprint -> base_link` 체인으로 확인됐다.

## 실행 명령

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_navigation duri_nav2_bringup.launch.py \
  gui:=false \
  verbose:=false
```

## 파일 목록

| 파일 | 설명 |
| --- | --- |
| `01_duri_nav2_node_list.txt` | Duri Gazebo + Nav2 node list |
| `02_duri_nav2_topic_list.txt` | Duri Gazebo + Nav2 topic list/type |
| `03_duri_nav2_lifecycle_states.txt` | Nav2 lifecycle active 상태 |
| `04_duri_nav2_tf_echo.txt` | `map -> odom`, `odom -> base_footprint` TF echo |
| `05_duri_nav2_odom_map_samples.txt` | `/odom`, `/map` 샘플 |
| `06_duri_nav2_tf_tree.pdf` | TF tree PDF |
| `06_duri_nav2_tf_tree.gv` | TF tree Graphviz 원본 |
| `07_duri_nav2_tf_topic_info.txt` | `/tf`, `/tf_static` publisher/subscriber 정보 |

## 판정

- `S14P31C205-1253`의 목표인 Duri Gazebo Nav2 bringup 및 TF/topic 연결 검증은 통과로 본다.
- 이번 결과는 goal 주행 성공 판정이 아니라 Nav2 stack이 Duri Gazebo topic/TF에 붙는지 보는 smoke test다.
- goal 주행과 `/cmd_vel -> /odom` 이동 검증은 `S14P31C205-1254`에서 이어서 확인한다.
