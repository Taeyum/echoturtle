# Gazebo 25deg RTAB-Map Multi-Session Guide

## 결론

Mari/Duri Gazebo RTAB-Map 검증은 앞으로 25도 카메라 조건을 기본값으로 사용한다.

이유는 실제 Mari 카메라 TF가 `base_link -> camera_link` 기준 pitch `25 deg`로 확인되었고, Gazebo에서 같은 조건으로 단일 세션 DB 생성과 DB 재사용이 가능함을 확인했기 때문이다.

## 용어

- RTAB-Map DB: RTAB-Map이 저장하는 장소 노드, 이미지, depth, odometry, graph 정보를 담은 데이터베이스 파일이다.
- 멀티세션: 같은 DB를 지우지 않고 다시 열어, 두 번째 주행 데이터를 기존 지도에 이어 붙이는 방식이다.
- loop closure: 지금 보는 장면이 예전에 본 장소와 같다고 인식해 그래프를 연결하는 동작이다.

## Jira 범위

| Jira | 판정 | 내용 |
| --- | --- | --- |
| `S14P31C205-1274` | 완료 | Gazebo `camera_pitch:=0.436332`가 실제 `camera_link` TF에 반영됨 |
| `S14P31C205-1275` | 완료 | 25도 카메라 조건 단일 세션 DB와 2D map 저장 |
| `S14P31C205-1276` | 완료 | 기존 DB를 `delete_db_on_start:=false`로 재사용하고 신규 trajectory 누적 확인 |
| `S14P31C205-1277` | 완료 | 0도 baseline 대비 25도 조건 채택 판정 |
| `S14P31C205-1278` | 완료 | 실행 명령, 증빙 경로, 판정 기준 정리 |

## 25도 적용 명령

Gazebo:

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_description gazebo_mari_large_park_realsense_light.launch.py \
  gui:=true \
  camera_pitch:=0.436332 \
  sim_camera_width:=424 \
  sim_camera_height:=240 \
  sim_camera_update_rate:=15 \
  sim_camera_visualize:=false
```

TF 확인:

```bash
ros2 run tf2_ros tf2_echo base_link camera_link
```

정상 기준:

```text
Rotation in RPY degree: [0.000, 25.000, 0.000]
```

## 단일 세션 DB 생성

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_description mari_rtabmap_realsense_light_local_odom.launch.py \
  rtabmap_viz:=true \
  database_path:=/home/ssafy/.ros/rtabmap/gazebo_25deg_mari_single_session.db \
  delete_db_on_start:=true \
  detection_rate:=3 \
  queue_size:=20 \
  approx_sync_max_interval:=0.08
```

저장:

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205
source /opt/ros/humble/setup.bash
source edge/jetson/ros2_ws/install/setup.bash

OUT=edge/jetson/assets/$(date +%F)_gazebo_25deg_mari_single_session
mkdir -p "$OUT"

cp /home/ssafy/.ros/rtabmap/gazebo_25deg_mari_single_session.db \
  "$OUT/gazebo_25deg_mari_single_session.db"

ros2 run nav2_map_server map_saver_cli \
  -t /rtabmap/map \
  -f "$OUT/gazebo_25deg_mari_single_session_map"
```

주의: RTAB-Map `.db` 원본은 용량이 커서 Git에는 포함하지 않는다. 로컬 재현을 위해 assets 폴더에 둘 수 있지만, 커밋 대상은 README, map yaml/pgm, topic/node/log 증빙으로 제한한다.

## 멀티세션 재사용

Baseline DB를 복사해서 재사용 테스트용 DB를 만든다.

```bash
BASE_DB=/home/ssafy/.ros/rtabmap/gazebo_25deg_mari_single_session.db
REUSE_DB=/home/ssafy/.ros/rtabmap/gazebo_25deg_mari_multisession_reuse.db

cp "$BASE_DB" "$REUSE_DB"
```

RTAB-Map을 DB 삭제 없이 실행한다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_description mari_rtabmap_realsense_light_local_odom.launch.py \
  rtabmap_viz:=true \
  database_path:=/home/ssafy/.ros/rtabmap/gazebo_25deg_mari_multisession_reuse.db \
  delete_db_on_start:=false \
  detection_rate:=3 \
  queue_size:=20 \
  approx_sync_max_interval:=0.08
```

## 0도 baseline 대비 25도 판정

기존 0도 baseline도 Gazebo RTAB-Map 자체는 동작했다. 기존 증빙은 아래에 있다.

- `edge/jetson/assets/2026-04-30_mari_park_world_rtabmap_baseline/`
- `edge/jetson/assets/2026-05-01_mari_large_park_rtabmap/`

하지만 0도 조건은 현재 실제 Mari 카메라 mount TF와 다르다. RTAB-Map은 RGB-D depth를 로봇 좌표계로 투영해서 map을 만들기 때문에, 카메라 pitch가 실제와 다르면 바닥, 낮은 장애물, 벽의 높이 해석이 달라진다. 따라서 실환경 전환을 목표로 하는 이번 작업에서는 0도 baseline보다 25도 조건을 우선한다.

| 항목 | 0도 baseline | 25도 조건 |
| --- | --- | --- |
| 실제 Mari TF 일치 | 불일치 | 일치 |
| Gazebo map 생성 | 가능 | 가능 |
| 단일 세션 DB 저장 | 기존 증빙 있음 | `2026-05-12_gazebo_25deg_mari_single_session` |
| DB 재사용 | 기존 DB reuse 절차 있음 | `2026-05-12_gazebo_25deg_mari_multisession_reuse` |
| 실환경 이전성 | 낮음 | 높음 |

최종 판정:

```text
25도 카메라 조건을 Gazebo RTAB-Map 및 멀티세션 검증의 기본 조건으로 채택한다.
0도 baseline은 과거 비교 자료로 유지하되, 이후 실환경 연결을 전제로 한 지도 생성/재사용 검증에서는 사용하지 않는다.
```

## 증빙

Precheck:

- `edge/jetson/assets/2026-05-12_gazebo_25deg_rtabmap_multisession_precheck/README.md`

단일 세션:

- `edge/jetson/assets/2026-05-12_gazebo_25deg_mari_single_session/README.md`
- local-only DB: `gazebo_25deg_mari_single_session.db`
- 2D map: `gazebo_25deg_mari_single_session_map.yaml`

멀티세션 재사용:

- `edge/jetson/assets/2026-05-12_gazebo_25deg_mari_multisession_reuse/README.md`
- local-only DB: `01_after_reuse_session.db`
- 2D map: `gazebo_25deg_mari_multisession_reuse_map.yaml`
- screenshot: `02_gazebo_25deg_mari_multisession_reuse_rtabmap_graph.png`

## 현재 한계

- 캡처 시점의 `/rtabmap/info`에서 `loop_closure_id`는 `0`이므로 강한 loop closure 성공으로 단정하지 않는다.
- 이번 판정은 "25도 TF 적용, 단일 세션 map 생성, DB 재사용 및 누적 확인"까지다.
- 다음 단계에서는 동일 경로 반복 주행에서 loop closure id와 visual inliers가 안정적으로 잡히는지 추가 확인한다.
