# Phase 5.2: Trash Snapshot Capture Design

날짜: 2026-05-19  
범위: RealSense RGB snapshot capture  
패키지: `trashbot_perception`

## 목표

이 문서는 쓰레기 사진 업로드 전에 필요한 "업로드할 이미지 만들기" 단계를 정의한다.

S3 업로드나 MQTT `image_url` 추가는 다음 단계에서 다룬다. Phase 5.2의 책임은 아래까지다.

```text
/confirmed_trash 발생
  -> 주변 RGB frame 확보
  -> 대표 frame 선택
  -> JPEG bytes 생성
  -> 선택적으로 로컬 debug 저장
```

즉 Phase 5.2의 산출물은 `image_url`이 아니라 `jpeg_bytes` 또는 로컬 debug JPEG 파일이다.

## 왜 먼저 필요한가

S3 업로드 기능은 업로드할 이미지 bytes가 있다는 전제에서 동작한다.

```text
S3 업로드:
  jpeg_bytes
    -> presigned URL 발급
    -> S3 PUT
    -> image_url
```

현재 perception pipeline에는 `/confirmed_trash` 시점의 이미지를 캡처하고 관리하는 기능이 없었다. 따라서 S3 업로드를 구현하기 전에 snapshot capture가 먼저 필요하다.

## 이미지 정책

초기 구현에서는 서비스용 원본 이미지를 우선한다.

| 이미지 | 설명 | Phase |
|---|---|---|
| 서비스용 원본 이미지 | bbox/class/confidence 표시가 없는 RGB 이미지 | 5.2A |
| 관리자용 annotated 이미지 | bbox, class, confidence, 3D 좌표가 표시된 이미지 | 5.2C 이후 |
| crop 이미지 | bbox 주변만 잘라낸 쓰레기 중심 이미지 | 5.2C 이후 |

서비스 화면에는 원본 이미지가 자연스럽다. 관리자/모델 검증 화면에는 annotated 이미지가 더 유용하지만, 백엔드 스키마에 `debug_image_url` 같은 필드가 필요할 수 있어 별도 협의가 필요하다.

## 단계별 문서

| 문서 | 상태 | 내용 |
|---|---|---|
| [5.2A Snapshot Recorder](./phase5_2A_Snapshot_Recorder.md) | 구현 완료 | `/confirmed_trash` 이후 RGB frame 3장 수집, middle frame JPEG 저장, 테스트 절차 |
| [5.2B Detection-aware Selector](./phase5_2B_Detection_Aware_Snapshot_Selector.md) | 구현 예정 | `/detected_objects_map` 기반으로 같은 쓰레기가 다시 보이는 frame만 후보로 선택 |
| [5.2C Service Crop and Debug Annotated Snapshot](./phase5_2C_Service_Crop_Debug_Annotated.md) | 구현 완료 | 서비스용 crop 이미지와 검수용 annotated crop 이미지 생성 |

## 단계별 설계 요약

### 5.2A. 3-frame snapshot capture

첫 구현 범위다.

```text
/confirmed_trash 수신
  -> 짧은 시간 동안 RGB frame 3장 확보
  -> 가운데 frame 선택
  -> JPEG encode
  -> 필요 시 /tmp/trashbot_snapshots 저장
  -> /trash_snapshots metadata publish
```

가운데 frame을 선택하는 이유:

```text
첫 번째 frame:
  쓰레기가 아직 화면 가장자리에 있거나 흔들릴 수 있음

마지막 frame:
  로봇이 이미 더 가까이 이동했거나 지나쳤을 수 있음

가운데 frame:
  짧은 burst의 대표 이미지로 안정적
```

5.2A에서는 "3장 모두에서 쓰레기가 다시 검출됐는지"까지 확인하지 않는다. 이미 `trash_aggregator`가 여러 프레임 누적으로 `/confirmed_trash`를 발행하기 때문이다.

### 5.2B. detection-aware snapshot selector

5.2A 이후 개선 단계다.

```text
/confirmed_trash 수신
  -> target trash_type, map position 확보
  -> 짧은 시간 동안 /detected_objects_map 감시
  -> 같은 class + 가까운 position이 3회 이상 확인되면
  -> 해당 후보 frame 중 가운데 frame 선택
```

이 단계는 "3장 모두 발견되면 가운데 장만 업로드"하는 아이디어를 더 정확히 구현한 형태다.

#### 중복 bbox/class 후보 처리

RealSense 화면 테스트 중 같은 물체에 여러 class box가 동시에 뜨는 현상을 확인했다.

예:

```text
하나의 캔 객체
  -> can 0.51
  -> plastic_container 0.37
```

이 현상은 이상한 버그라기보다 YOLO 계열 모델에서 충분히 나올 수 있는 후처리 결과다. 모델은 한 물체에 대해 여러 후보 box를 만들고, 마지막에 NMS로 겹치는 후보를 정리한다.

기본 NMS는 보통 class별로 따로 적용된다.

```text
기본 NMS:
  can 후보끼리 정리
  plastic_container 후보끼리 정리
  서로 다른 class면 같은 물체 위에서도 둘 다 남을 수 있음
```

이번 파이프라인에서는 하나의 실제 쓰레기를 하나의 class로 보고 snapshot trigger와 서버 보고를 이어가는 것이 더 중요하다. 그래서 `realsense_3d_publisher`에 class-agnostic NMS 옵션을 추가했고, `ai_pipeline.launch.py`에서는 기본값을 `agnostic_nms:=true`로 둔다.

```text
agnostic NMS:
  class와 무관하게 겹치는 bbox끼리 비교
  confidence가 높은 후보 위주로 남김
```

주의할 점도 있다. 병뚜껑과 담배꽁초처럼 서로 다른 작은 물체가 아주 가까이 붙어 있으면 agnostic NMS가 한쪽 후보를 눌러버릴 수 있다. 따라서 현재 기본값은 `true`로 두되, 실제 로봇 테스트에서 작은 쓰레기 조합을 보며 유지 여부를 결정한다.

테스트 실행 시 필요하면 아래처럼 끌 수 있다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  agnostic_nms:=false
```

### 5.2C. best-frame and debug artifact

관리자/모델 검증 품질을 높이는 단계다.

후보 기능:

```text
3장 중 blur가 가장 적은 frame 선택
bbox가 중앙에 가까운 frame 선택
원본 image_url과 debug_image_url 분리
crop image 생성
annotated image 생성
```

단, `debug_image_url`은 현재 인프라 문서의 필수 요구사항이 아니다. 백엔드 스키마와 프론트 표시 정책 협의 후 추가한다.

현재 5.2C에서는 `service_crop`과 `debug_crop_annotated`를 로컬 debug 파일로 생성한다. S3 업로드 단계에서는 `service_crop`을 기본 사용자 이미지로 쓰는 방향이 자연스럽다.

### 5.2D. stop-and-verify capture with task coordinator

최종 목표에 가까운 설계다. 이동 중에 찍힌 이미지는 모션블러가 생기기 쉽고, 쓰레기가 작게 보일 수 있다. 따라서 서버에 보낼 대표 사진은 로봇이 정지한 상태에서 다시 탐지한 뒤 캡처하는 편이 더 좋다.

목표 흐름:

```text
1. 쓰레기 후보 발견
2. 쓰레기 근처로 접근
3. 로봇 정지
4. 정지 상태에서 재탐지
5. snapshot capture
6. S3 업로드
7. trash_detected + image_url 서버 전송
8. 쓰레기 처리 행동 시작
```

현재 로봇 상태 이름에 맞추면 아래 흐름으로 해석할 수 있다.

```text
PATROLLING
  -> SUCTION_APPROACHING 또는 PUSH_APPROACHING
  -> SUCTION_VERIFYING 또는 PUSH_VERIFYING
  -> trash_detected publish
  -> SUCTION_EXECUTING 또는 PUSH_EXECUTING
```

5.2D는 단순 스냅샷 유틸의 범위를 넘어 `Trash_Task_Coordinator_Design.md`와 연결된다. 따라서 5.2A~5.2C를 통해 스냅샷 기능을 안정화한 뒤 task coordinator 단계에서 구현한다.

## 현재 구현 파일

```text
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/trash_snapshot.py
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/trash_snapshot_recorder.py
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/realsense_3d_publisher.py
edge/jetson/ros2_ws/src/trashbot_perception/launch/ai_pipeline.launch.py
```

역할:

| 파일 | 역할 |
|---|---|
| `trash_snapshot.py` | middle frame 선택, JPEG encode, debug 저장을 담당하는 순수 Python 유틸 |
| `trash_snapshot_recorder.py` | ROS2 topic을 구독해 `/confirmed_trash` 발생 시 RGB frame burst를 수집하고 JPEG 저장 |
| `realsense_3d_publisher.py` | YOLO 2D bbox metadata를 `/detected_objects_2d`로 발행 |
| `ai_pipeline.launch.py` | RealSense/YOLO pipeline 실행 시 `trash_snapshot_recorder`를 함께 실행 |

## 현재 완료 기준

- [x] `trash_snapshot.py` 유틸 구현
- [x] `trash_snapshot_recorder` ROS2 node 구현
- [x] `/confirmed_trash` trigger 수신
- [x] RealSense RGB frame 3장 burst 수집
- [x] middle frame JPEG encode
- [x] `/tmp/trashbot_snapshots` debug 저장 옵션
- [x] `/trash_snapshots` metadata topic 발행
- [x] 5.2C service crop/debug annotated crop 생성
- [ ] 5.2B detection-aware selector 구현
- [ ] Phase 5.1 S3 upload에서 `jpeg_bytes` 또는 snapshot file 사용
- [ ] 5.2D task coordinator와 연결
