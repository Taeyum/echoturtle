# 2026-05-12 Gazebo 25deg Mari RTAB-Map Single Session

## 결론

- 25도 카메라 조건에서 Mari Gazebo RTAB-Map 단일 세션 baseline DB를 생성했다.
- RTAB-Map 2D occupancy map을 `/rtabmap/map`에서 저장했다.
- 단일 세션 기준 DB와 map은 이후 멀티세션 재사용 검증의 baseline으로 사용한다.

## 실행 조건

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

RTAB-Map:

```bash
ros2 launch trashbot_description mari_rtabmap_realsense_light_local_odom.launch.py \
  rtabmap_viz:=true \
  database_path:=/home/ssafy/.ros/rtabmap/gazebo_25deg_mari_single_session.db \
  delete_db_on_start:=true \
  detection_rate:=3 \
  queue_size:=20 \
  approx_sync_max_interval:=0.08
```

Map 저장:

```bash
ros2 run nav2_map_server map_saver_cli \
  -t /rtabmap/map \
  -f edge/jetson/assets/2026-05-12_gazebo_25deg_mari_single_session/gazebo_25deg_mari_single_session_map
```

## 파일 목록

| 파일 | 설명 |
| --- | --- |
| `gazebo_25deg_mari_single_session.db` | 25도 카메라 조건 단일 세션 RTAB-Map DB. 용량 때문에 Git에는 포함하지 않고 로컬에만 보관 |
| `gazebo_25deg_mari_single_session_map.yaml` | `/rtabmap/map`에서 저장한 occupancy map metadata |
| `gazebo_25deg_mari_single_session_map.pgm` | `/rtabmap/map`에서 저장한 occupancy map image |
| `rtabmap_info_once.txt` | `/rtabmap/info` 1회 수집 결과 |
| `rtabmap_map_once.txt` | `/rtabmap/map` 1회 수집 결과 |
| `topic_list.txt` | 단일 세션 실행 중 topic list |
| `node_list.txt` | 단일 세션 실행 중 node list |
| `map_once.txt` | `/map` 확인 시도 결과. 실제 map saver 대상은 `/rtabmap/map` |

## 저장 결과

```text
DB size: 183 MB
map image size: 435 x 533
resolution: 0.05 m/cell
origin: [-4.25, -13.1, 0]
```

DB 원본은 RTAB-Map 재현용 로컬 산출물로 유지하되, Git 커밋에는 포함하지 않는다. 커밋 대상은 README, map yaml/pgm, topic/node/log 증빙이다.

## 판정

- 이 폴더는 `S14P31C205-1275`의 핵심 증빙이다.
- 25도 카메라 조건에서 단일 세션 map과 DB 생성이 가능함을 확인했다.
- `/map`이 아니라 `/rtabmap/map`을 저장 대상으로 사용해야 한다.
