# 2026-05-12 Gazebo 25deg RTAB-Map Multi-Session Precheck

## 결론

- `camera_pitch:=0.436332`가 Gazebo Mari `camera_link` TF에 반영되는지 먼저 확인했다.
- `tf2_echo base_link camera_link`에서 RPY degree가 `0.000 25.000 0.000`으로 확인되어 25도 카메라 조건은 정상 적용된 것으로 판단한다.
- RTAB-Map 입력 토픽과 `/rtabmap/*` 출력 토픽이 살아 있는지 확인했고, 이후 단일 세션 DB 생성과 DB 재사용 검증으로 넘어갔다.

## 파일 목록

| 파일 | 설명 |
| --- | --- |
| `01_topic_list.txt` | 25도 Gazebo + RTAB-Map 실행 중 topic list |
| `02_camera_pitch_tf.txt` | `base_link -> camera_link` TF 확인 결과 |
| `03_rtabmap_info_once.txt` | `/rtabmap/info` 1회 수집 결과 |
| `04_rtabmap_mapdata_once.txt` | `/rtabmap/mapData` 1회 수집 결과 |
| `05_rtabmap_occupancy_once.txt` | `/rtabmap/map` occupancy grid 1회 수집 결과 |
| `06_db_file_check.txt` | RTAB-Map DB 파일 존재 여부 확인 |

## 판정

- 이 폴더는 `S14P31C205-1274`의 핵심 증빙이다.
- 25도 카메라 조건 자체가 TF에 반영되는지 확인하는 precheck이므로, map 품질 판정은 단일 세션과 멀티세션 폴더에서 별도로 판단한다.
