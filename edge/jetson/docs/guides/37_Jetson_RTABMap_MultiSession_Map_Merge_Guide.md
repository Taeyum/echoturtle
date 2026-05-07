# Jetson RTAB-Map Multi-Session Map Merge Guide

## 목적

RTAB-Map으로 저장한 복수 세션 DB를 하나의 검증 DB로 재처리하여, 반복 주행 지도를 이어 붙일 수 있는지 확인한다.

이 문서는 `36_Jetson_RTABMap_MultiSession_DB_Reuse_Guide.md` 다음 단계이다. 36번 문서는 같은 DB를 다시 여는 절차를 고정하고, 이 문서는 저장된 세션을 `rtabmap-reprocess`로 병합/재최적화하는 절차를 고정한다.

## 용어

- 세션: RTAB-Map을 한 번 실행해서 저장한 주행 기록이다.
- map merge: 여러 세션의 graph와 map 데이터를 하나의 DB에서 다시 최적화해 같은 지도처럼 다루는 작업이다.
- loop closure: 이미 지나간 장소를 다시 알아보고 두 위치를 연결하는 판단이다. 멀티세션 merge 품질은 대부분 loop closure가 얼마나 안정적으로 잡히는지에 달려 있다.

## 입력 DB 준비

먼저 record/reuse 절차로 DB를 만든다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205
source /opt/ros/humble/setup.bash
source edge/jetson/ros2_ws/install/setup.bash

bash edge/jetson/scripts/rtabmap_multisession_record.sh \
  ~/.ros/rtabmap/mari_multisession.db \
  3
```

이후 같은 DB를 재사용해 두 번째 세션을 누적한다.

```bash
bash edge/jetson/scripts/rtabmap_multisession_reuse.sh \
  ~/.ros/rtabmap/mari_multisession.db \
  3
```

세션을 별도 DB 파일로 나누어 저장한 경우에도 merge 검증은 가능하다.

```text
~/.ros/rtabmap/mari_session_a.db
~/.ros/rtabmap/mari_session_b.db
```

## 방법 A: 누적 DB 재처리

record/reuse로 이미 하나의 DB에 여러 세션이 들어간 경우에는 이 방법을 먼저 사용한다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205
source /opt/ros/humble/setup.bash

RTABMAP_MERGE_OVERWRITE=true \
bash edge/jetson/scripts/rtabmap_multisession_merge_verify.sh \
  ~/.ros/rtabmap/mari_multisession_merged.db \
  ~/.ros/rtabmap/mari_multisession.db
```

## 방법 B: 여러 DB append merge

세션별 DB가 따로 있으면 아래처럼 입력 DB를 여러 개 넘긴다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205
source /opt/ros/humble/setup.bash

RTABMAP_MERGE_OVERWRITE=true \
bash edge/jetson/scripts/rtabmap_multisession_merge_verify.sh \
  ~/.ros/rtabmap/mari_multisession_merged.db \
  ~/.ros/rtabmap/mari_session_a.db \
  ~/.ros/rtabmap/mari_session_b.db
```

입력이 여러 개인 경우 스크립트는 내부적으로 `rtabmap-reprocess -a "input1.db;input2.db" output.db` 형태를 사용한다. `-a`는 append mode이며, 첫 DB 위에 다음 DB들을 이어서 재처리한다.

## 출력 파일

기본 출력 DB:

```text
~/.ros/rtabmap/mari_multisession_merged.db
```

검증 리포트 디렉터리:

```text
~/.ros/rtabmap/mari_multisession_merged_merge_report/
```

리포트에 저장되는 파일:

| 파일 | 의미 |
| --- | --- |
| `summary.txt` | 입력/출력 DB와 생성 파일 요약 |
| `input_0_info.txt` | 첫 번째 입력 DB 정보 |
| `input_1_info.txt` | 두 번째 입력 DB 정보 |
| `output_info.txt` | merged DB 정보 |
| `reprocess.log` | `rtabmap-reprocess` 실행 로그 |

## 결과 확인

DB Viewer로 merged DB를 연다.

```bash
rtabmap-databaseViewer ~/.ros/rtabmap/mari_multisession_merged.db
```

확인할 내용:

- 왼쪽/오른쪽 패널에서 서로 다른 세션 노드가 보이는지
- `Map ID`가 둘 이상 존재하는지
- Parents/Children 연결이 세션 사이에 생겼는지
- optimized pose가 크게 튀지 않는지
- 2D grid 또는 3D cloud가 한쪽으로 무너져 보이지 않는지

## 검증 결과 예시

2026-05-07 기준 Mari Gazebo 반복 주행 DB로 아래 결과를 확인했다.

| 항목 | 결과 |
| --- | --- |
| 입력 DB | `~/.ros/rtabmap/mari_multisession.db` |
| 출력 DB | `~/.ros/rtabmap/mari_multisession_merged.db` |
| 입력 DB 크기 | 145 MB |
| 출력 DB 크기 | 146 MB |
| Sessions | 3 |
| LTM nodes | 622 |
| Global graph | 622 poses / 756 links |
| Optimized graph | 51 poses |
| Total loop closures | 3 |
| Occupancy grid 저장 | 완료 |

이 결과는 DB 레벨에서 기존 세션을 읽고 재처리한 merged DB가 정상 생성되었음을 의미한다. 다만 멀티세션 품질은 `databaseViewer`에서 세션 간 연결과 map 뒤틀림 여부를 추가로 육안 확인해야 한다.

## 결과 캡처 및 비교 자료

`S14P31C205-681` 검증 결과 캡처와 입력/출력 DB 비교 요약은 아래 경로에 정리했다.

```text
edge/jetson/assets/2026-05-07_rtabmap_multisession_map_merge/README.md
edge/jetson/assets/2026-05-07_rtabmap_multisession_map_merge/02_mari_multisession_merged_database_viewer.png
```

## 성공 기준

- `mari_multisession_merged.db`가 생성됨
- `reprocess.log`에 치명적인 DB missing 또는 sensor data missing 에러가 없음
- `output_info.txt`에서 입력 DB 대비 노드 수가 유지되거나 증가함
- `databaseViewer`에서 이전 세션과 신규 세션을 함께 확인 가능
- 세션 사이 loop closure 또는 graph 연결 후보를 육안으로 확인 가능

## 실패로 판단할 조건

- merged DB가 생성되지 않음
- 세션 중 하나만 output DB에 남음
- 같은 장소인데 graph가 서로 완전히 떨어져 있음
- 반복되는 물체 때문에 잘못된 loop closure가 잡혀 map이 접히거나 뒤틀림
- 카메라/odom/IMU TF 차이 때문에 세션 간 scale 또는 yaw가 크게 어긋남

## 캡처 권장

결과 캡처는 아래 경로에 저장한다.

```text
edge/jetson/assets/2026-05-07_rtabmap_multisession_map_merge/
```

권장 파일명:

```text
01_mari_multisession_reprocess_terminal.png
02_mari_multisession_merged_database_viewer.png
03_mari_multisession_map_merge_comparison.png
```

## 현재 검증 범위

이 단계의 목표는 자율주행과 연결하기 전, RTAB-Map DB 레벨에서 복수 세션을 하나의 재사용 가능한 지도 후보로 만들 수 있는지 확인하는 것이다.

Nav2 waypoint 주행, YOLO 쓰레기 좌표 등록, 두 로봇 간 map 공유는 이 절차가 안정화된 뒤 별도 작업으로 연결한다.
