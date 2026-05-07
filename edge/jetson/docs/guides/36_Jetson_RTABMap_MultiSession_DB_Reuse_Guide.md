# Jetson RTAB-Map Multi-Session DB Reuse Guide

## 목적

RTAB-Map 세션 DB를 반복 주행에 재사용하기 위한 최소 실행 절차를 고정한다.

이 문서는 멀티세션 지도 재사용 검증의 첫 단계이다. 여기서는 map merge 품질을 판단하지 않고, 같은 DB 파일을 새로 만들고 다시 여는 절차가 재현되는지만 확인한다.

## 전제

- Mari Gazebo 또는 실제 D435i 입력이 이미 RGB-D 토픽을 publish 중이어야 한다.
- `trashbot_description` ROS2 패키지가 빌드되어 있어야 한다.
- RTAB-Map은 `/odometry/local` 기반 launch를 사용한다.
- DB 파일 자체는 커밋하지 않는다. 경로와 실행 절차만 저장소에 남긴다.

## DB 경로 규칙

기본 DB 경로:

```bash
~/.ros/rtabmap/mari_multisession.db
```

권장 파일명:

```text
mari_multisession_<장소>_<날짜>.db
```

예시:

```bash
~/.ros/rtabmap/mari_multisession_stage4_2026-05-06.db
```

## 새 DB 생성

첫 번째 주행은 기존 DB를 삭제하고 새 DB를 만든다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205
source /opt/ros/humble/setup.bash
source edge/jetson/ros2_ws/install/setup.bash

bash edge/jetson/scripts/rtabmap_multisession_record.sh \
  ~/.ros/rtabmap/mari_multisession.db \
  3
```

내부적으로 아래 값을 사용한다.

```text
database_path:=~/.ros/rtabmap/mari_multisession.db
delete_db_on_start:=true
detection_rate:=3
```

## 기존 DB 재사용

두 번째 주행은 같은 DB를 지우지 않고 다시 연다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205
source /opt/ros/humble/setup.bash
source edge/jetson/ros2_ws/install/setup.bash

bash edge/jetson/scripts/rtabmap_multisession_reuse.sh \
  ~/.ros/rtabmap/mari_multisession.db \
  3
```

내부적으로 아래 값을 사용한다.

```text
database_path:=~/.ros/rtabmap/mari_multisession.db
delete_db_on_start:=false
detection_rate:=3
```

## delete_db_on_start 기준

| 상황 | 값 | 의미 |
| --- | --- | --- |
| 기준 DB를 새로 만들 때 | `true` | 기존 DB를 삭제하고 새 세션 시작 |
| 기존 지도를 다시 사용할 때 | `false` | DB를 유지하고 이전 graph/map을 재사용 |
| 실험이 꼬였을 때 | `true` | 깨끗한 기준 DB로 다시 시작 |
| 멀티세션 재현성 확인 | `false` | 같은 DB를 반복 실행 |

## 확인 항목

새 DB 생성 후 확인:

```bash
ls -lh ~/.ros/rtabmap/mari_multisession.db
```

DB를 viewer로 열어 확인:

```bash
rtabmap-databaseViewer ~/.ros/rtabmap/mari_multisession.db
```

확인할 내용:

- graph 노드가 생성되는지
- RGB-D 이미지가 저장되는지
- odom 정보가 저장되는지
- 3D map 또는 cloud가 viewer에서 보이는지

## 완료 기준

- `rtabmap_multisession_record.sh`로 DB 생성 가능
- `rtabmap_multisession_reuse.sh`로 같은 DB 재사용 가능
- `delete_db_on_start:=true/false` 기준이 문서화됨
- DB 파일 경로와 실행 명령이 고정됨

## 검증 결과

검증 일시: 2026-05-06

검증 환경:

- Mari Gazebo simulation
- D435i RGB-D simulation topic
- `/odom` 기반 encoder/IMU 보정 RTAB-Map launch
- DB 경로: `~/.ros/rtabmap/mari_multisession.db`

확인 결과:

- `record.sh` 실행으로 새 DB 생성 확인
- `reuse.sh` 실행에서 `delete_db_on_start:=false`로 같은 DB 재사용 확인
- reuse 실행 중 `/rtabmap/info`, `/rtabmap/mapData`, `/odometry/local` 계열 토픽 확인
- `rtabmap-databaseViewer`에서 저장된 노드와 RGB-D 프레임 확인

DB 파일 크기:

```text
첫 record 저장 후 백업 DB: 81M
reuse 종료 후 최종 DB: 119M
```

검증 캡처:

- [01_mari_rtabmap_multisession_db_viewer_nodes.png](../../assets/2026-05-06_rtabmap_multisession_db_reuse/01_mari_rtabmap_multisession_db_viewer_nodes.png)

현재 검증 범위:

- 같은 DB를 삭제하지 않고 다시 열어 이전 세션 데이터를 확인하는 절차까지 검증했다.
- 다른 로봇 또는 다른 장소에서 생성한 DB를 병합하는 map merge 품질 검증은 다음 작업 범위로 남긴다.

## 다음 단계

이 절차가 안정화되면 다음 작업에서 복수 세션 기반 map merge를 검증한다.

- [37 Jetson RTAB-Map Multi-Session Map Merge Guide](37_Jetson_RTABMap_MultiSession_Map_Merge_Guide.md)
