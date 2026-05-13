# Trash Pose Projector Mock Guide

## 결론

`S14P31C205-1282`의 첫 구현 범위는 실제 AI 인식 없이 mock 쓰레기 위치를 `camera_color_optical_frame`에서 `map` frame으로 변환하고 RViz marker로 표시하는 것이다.

현재는 live detection marker와 첫 detection을 map에 고정하는 locked landmark marker까지 검증했다.

```text
mock trash point in camera frame
-> TF transform to map frame
-> /trash/map_point
-> /trash/markers
-> optional /trash/locked_point and /trash/locked_markers
```

## 현재 진행상황

- `trashbot_navigation/scripts/trash_pose_projector_mock.py` 추가
- `/trash/mock_point_camera` publish
- `/trash/map_point` publish
- `/trash/markers` publish
- `lock_first_detection:=true`일 때 `/trash/locked_point`와 `/trash/locked_markers` publish
- `camera_color_optical_frame -> map` TF가 준비되면 map 좌표로 변환
- TF가 없으면 노드는 종료하지 않고 대기 warning만 출력
- Gazebo + RTAB-Map + RViz에서 live marker와 locked marker 표시를 확인

## 실행 전 조건

Gazebo와 RTAB-Map이 먼저 떠 있어야 한다.

최소 TF 체인은 아래처럼 이어져야 한다.

```text
map -> odom -> base_link -> camera_link -> camera_color_optical_frame
```

TF 확인:

```bash
ros2 run tf2_ros tf2_echo map camera_color_optical_frame
```

## 실행

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 run trashbot_navigation trash_pose_projector_mock.py \
  --ros-args \
  -p target_frame:=map \
  -p camera_frame:=camera_color_optical_frame \
  -p mock_forward_m:=1.2 \
  -p mock_right_m:=0.0 \
  -p mock_down_m:=0.0 \
  -p project_to_floor:=true \
  -p floor_z_m:=0.0 \
  -p lock_first_detection:=false
```

첫 detection을 `map` frame에 고정하려면 아래처럼 실행한다.

```bash
ros2 run trashbot_navigation trash_pose_projector_mock.py \
  --ros-args \
  -p target_frame:=map \
  -p camera_frame:=camera_color_optical_frame \
  -p mock_forward_m:=1.2 \
  -p mock_right_m:=0.0 \
  -p mock_down_m:=0.0 \
  -p project_to_floor:=true \
  -p floor_z_m:=0.0 \
  -p lock_first_detection:=true
```

## Topic

| Topic | Type | 설명 |
| --- | --- | --- |
| `/trash/mock_point_camera` | `geometry_msgs/msg/PointStamped` | camera frame 기준 mock 쓰레기 위치 |
| `/trash/map_point` | `geometry_msgs/msg/PointStamped` | map frame 기준 쓰레기 위치 |
| `/trash/markers` | `visualization_msgs/msg/Marker` | RViz 표시용 쓰레기 marker |
| `/trash/locked_point` | `geometry_msgs/msg/PointStamped` | 첫 detection을 map frame에 고정한 쓰레기 위치 |
| `/trash/locked_markers` | `visualization_msgs/msg/Marker` | RViz 표시용 고정 landmark marker |

## RViz 확인

RViz 설정:

```text
Fixed Frame: map
Add -> Marker
Topic: /trash/markers
```

정상 기준:

- RTAB-Map map 위에 주황색 구형 marker가 표시된다.
- `/trash/map_point`의 `header.frame_id`가 `map`이다.
- marker 위치가 로봇 전방 mock 거리와 일관되게 움직인다.
- `lock_first_detection:=true`이면 `/trash/locked_markers` marker는 로봇 이동 후에도 첫 map 위치에 남아 있다.

## 증빙 저장

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205
source /opt/ros/humble/setup.bash
source edge/jetson/ros2_ws/install/setup.bash

OUT=edge/jetson/assets/$(date +%F)_trash_pose_projector_mock
mkdir -p "$OUT"

ros2 topic list -t | sort > "$OUT/topic_list.txt"
ros2 node list | sort > "$OUT/node_list.txt"
ros2 topic echo /trash/mock_point_camera --once > "$OUT/mock_point_camera_once.txt"
ros2 topic echo /trash/map_point --once > "$OUT/trash_map_point_once.txt"
ros2 topic echo /trash/markers --once > "$OUT/trash_marker_once.txt"
ros2 topic echo /trash/locked_point --once > "$OUT/trash_locked_point_once.txt"
ros2 topic echo /trash/locked_markers --once > "$OUT/trash_locked_marker_once.txt"
timeout 5 ros2 run tf2_ros tf2_echo map camera_color_optical_frame > "$OUT/map_to_camera_tf.txt"
```

## 다음 단계

1. 실제 detector가 bbox와 depth를 주면 mock point 대신 camera frame 3D point를 입력한다.
2. `/trash/events` 메시지로 확장해 `suctionable`, `confidence`, `map_session_id`, `status`를 포함한다.
3. locked trash landmark를 Nav2 goal 또는 Duri-to-Mari 전달 메시지로 변환하는 bridge를 작성한다.
