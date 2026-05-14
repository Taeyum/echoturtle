# 2026-05-12 Gazebo 25deg Mari RTAB-Map Multi-Session Reuse

## 결론

- 25도 카메라 조건의 단일 세션 DB를 복사한 뒤 `delete_db_on_start:=false`로 다시 열어 멀티세션 재사용을 검증했다.
- 재사용 후 DB 크기가 `256 MB -> 524 MB` 수준으로 증가했고, RTAB-Map GUI에서 기존 지도 위에 신규 trajectory와 point cloud가 함께 누적되는 것을 확인했다.
- `labels_values`가 `map0,map1`로 기록되어 DB 재사용 후 두 번째 map label이 생성된 것을 확인했다.
- 현재 판정은 "25도 조건에서 DB 재사용 및 동일 지도 누적 1차 성공"이다. 단, 반복 주행 기반 loop closure 안정성은 다음 검증에서 더 확인한다.

## 실행 조건

Baseline DB 복사:

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205
source /opt/ros/humble/setup.bash
source edge/jetson/ros2_ws/install/setup.bash

BASE_DB=/home/ssafy/.ros/rtabmap/gazebo_25deg_mari_single_session.db
REUSE_DB=/home/ssafy/.ros/rtabmap/gazebo_25deg_mari_multisession_reuse.db

cp "$BASE_DB" "$REUSE_DB"
```

RTAB-Map 재사용 실행:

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

Map 저장:

```bash
ros2 run nav2_map_server map_saver_cli \
  -t /rtabmap/map \
  -f edge/jetson/assets/2026-05-12_gazebo_25deg_mari_multisession_reuse/gazebo_25deg_mari_multisession_reuse_map
```

## 파일 목록

| 파일 | 설명 |
| --- | --- |
| `00_baseline_before_reuse.db` | 재사용 실행 전 baseline DB 백업. 용량 때문에 Git에는 포함하지 않고 로컬에만 보관 |
| `01_after_reuse_session.db` | `delete_db_on_start:=false` 재사용 실행 후 DB. 용량 때문에 Git에는 포함하지 않고 로컬에만 보관 |
| `02_gazebo_25deg_mari_multisession_reuse_rtabmap_graph.png` | RTAB-Map GUI에서 기존/신규 trajectory와 3D map이 함께 보이는 화면 증빙 |
| `gazebo_25deg_mari_multisession_reuse_map.yaml` | 재사용 후 `/rtabmap/map` 저장 metadata |
| `gazebo_25deg_mari_multisession_reuse_map.pgm` | 재사용 후 `/rtabmap/map` 저장 image |
| `rtabmap_info_after_reuse.txt` | 재사용 후 `/rtabmap/info` 1회 수집 결과 |
| `rtabmap_map_after_reuse.txt` | 재사용 후 `/rtabmap/map` 1회 수집 결과 |
| `topic_list_after_reuse.txt` | 재사용 실행 중 topic list |
| `node_list_after_reuse.txt` | 재사용 실행 중 node list |

## 저장 결과

```text
baseline DB backup: 256 MB
after reuse DB: 524 MB
map image size: 454 x 533
resolution: 0.05 m/cell
origin: [-5.2, -13.1, 0]
labels_values: map0,map1
```

DB 원본은 RTAB-Map 재현용 로컬 산출물로 유지하되, Git 커밋에는 포함하지 않는다. 커밋 대상은 README, map yaml/pgm, screenshot, topic/node/log 증빙이다.

## 판정

- 이 폴더는 `S14P31C205-1276`의 핵심 증빙이다.
- 기존 DB를 지우지 않고 다시 열었고, 신규 세션 데이터가 DB와 RTAB-Map GUI에 누적되는 것을 확인했다.
- `loop_closure_id`는 캡처 시점에서 `0`이므로 강한 loop closure 성공으로 단정하지 않는다.
- 이번 완료 기준은 "DB 재사용과 기존 지도 위 누적 확인"이며, 반복 주행 기반 loop closure 안정성은 후속 작업에서 별도로 본다.
