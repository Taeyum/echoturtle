# Phase 5.2A: Snapshot Recorder

날짜: 2026-05-19  
범위: `/confirmed_trash` 기반 RGB snapshot capture  
패키지: `trashbot_perception`

## 목표

5.2A는 `/confirmed_trash`가 발행되었을 때 RealSense RGB frame을 짧게 모아 대표 이미지를 JPEG로 저장하는 첫 구현 단계다.

```text
/camera/camera/color/image_raw
/confirmed_trash
  -> trash_snapshot_recorder
  -> RGB frame 3장 수집
  -> 가운데 frame 선택
  -> JPEG encode
  -> /tmp/trashbot_snapshots/*.jpg 저장
  -> /trash_snapshots JSON metadata publish
```

현재 단계에서는 S3 업로드를 하지 않는다. S3 업로드는 Phase 5.1에서 `jpeg_bytes` 또는 저장된 snapshot file을 받아 처리한다.

## 구현 파일

```text
trashbot_perception/trash_snapshot.py
```

| 파일 | 역할 |
|---|---|
| `trash_snapshot.py` | 이미지 선택, JPEG encode, debug 저장 유틸 |

## `trash_snapshot.py` 코드 리뷰

`trash_snapshot.py`는 ROS2 node가 아니다. 다른 node에서 import해서 쓰는 순수 Python 유틸이다.

### `SnapshotFrame`

```python
@dataclass(frozen=True)
class SnapshotFrame:
    image: np.ndarray
    stamp_sec: float
```

한 장의 OpenCV image와 timestamp를 묶는다.

`@dataclass(frozen=True)`는 생성 후 값을 바꾸지 못하게 한다. snapshot frame은 "그 시점의 이미지 기록"이므로 중간에 image나 timestamp가 바뀌지 않는 편이 안전하다.

### `SnapshotCaptureConfig`

```python
@dataclass(frozen=True)
class SnapshotCaptureConfig:
    burst_size: int = 3
    jpeg_quality: int = 85
    snapshot_dir: str = "/tmp/trashbot_snapshots"
    save_debug_image: bool = False
```

스냅샷 설정을 모아둔다.

| 필드 | 기본값 | 의미 |
|---|---:|---|
| `burst_size` | `3` | 몇 장을 모아 대표 이미지를 고를지 |
| `jpeg_quality` | `85` | JPEG 압축 품질 |
| `snapshot_dir` | `/tmp/trashbot_snapshots` | debug 저장 경로 |
| `save_debug_image` | `False` | 로컬 파일 저장 여부 |

`normalized_burst_size()`는 burst size를 1 이상의 홀수로 보정한다. 가운데 frame을 고르려면 3, 5 같은 홀수가 다루기 쉽다.

`normalized_jpeg_quality()`는 OpenCV JPEG 품질을 1~100 범위로 보정한다.

### `select_middle_frame`

```python
ordered = list(frames)
if not ordered:
    return None
return ordered[len(ordered) // 2]
```

여러 frame 중 가운데 frame을 고른다.

`//`는 정수 나눗셈이다. 3장이면 `3 // 2 = 1`이므로 두 번째 frame을 선택한다.

### `encode_jpeg`

```python
ok, encoded = cv2.imencode(
    ".jpg",
    image,
    [int(cv2.IMWRITE_JPEG_QUALITY), quality],
)
return encoded.tobytes()
```

OpenCV image를 메모리 안에서 JPEG로 압축하고 Python `bytes`로 변환한다. 이 bytes가 이후 S3 PUT body가 될 수 있다.

### `save_jpeg_bytes`

```python
directory = Path(snapshot_dir)
directory.mkdir(parents=True, exist_ok=True)
path = directory / filename
path.write_bytes(jpeg_bytes)
```

JPEG bytes를 로컬 debug 파일로 저장한다.

`parents=True`는 중간 폴더까지 만들고, `exist_ok=True`는 이미 폴더가 있어도 에러를 내지 않는다.

### `build_snapshot_filename`

```python
safe_trash_id = "".join(
    ch if ch.isalnum() or ch in {"_", "-"} else "_" for ch in trash_id
)
stamp_ms = int(stamp_sec * 1000)
return f"{safe_trash_id}_{stamp_ms}.jpg"
```

파일명에 위험한 문자가 들어가지 않도록 `trash_id`를 정리하고 timestamp를 붙인다.

## `trash_snapshot_recorder.py` 코드 리뷰

`trash_snapshot_recorder.py`는 실제 ROS2 topic과 연결되는 node 파일이다.

```bash
ros2 run trashbot_perception trash_snapshot_recorder
```

또는 `ai_pipeline.launch.py`로 RealSense/YOLO pipeline을 실행하면 기본값으로 함께 실행된다.

### 주요 topic

| 방향 | Topic | Type | 의미 |
|---|---|---|---|
| subscribe | `/camera/camera/color/image_raw` | `sensor_msgs/msg/Image` | RealSense RGB frame |
| subscribe | `/confirmed_trash` | `vision_msgs/msg/Detection3DArray` | `trash_aggregator`가 확정한 쓰레기 |
| publish | `/trash_snapshots` | `std_msgs/msg/String` | snapshot metadata JSON |

### 주요 parameter

| Parameter | 기본값 | 의미 |
|---|---:|---|
| `color_topic` | `/camera/camera/color/image_raw` | 캡처할 RGB image topic |
| `confirmed_topic` | `/confirmed_trash` | snapshot trigger topic |
| `output_topic` | `/trash_snapshots` | snapshot metadata 발행 topic |
| `burst_size` | `3` | 확정 이벤트 이후 모을 RGB frame 수 |
| `jpeg_quality` | `85` | JPEG encode 품질 |
| `snapshot_dir` | `/tmp/trashbot_snapshots` | debug JPEG 저장 경로 |
| `save_debug_image` | `true` | 로컬 debug image 저장 여부 |
| `pending_timeout_sec` | `3.0` | frame이 안 들어올 때 snapshot 요청을 버리는 시간 |

### `ConfirmedTrashSnapshotRequest`

```python
@dataclass
class ConfirmedTrashSnapshotRequest:
    trash_id: str
    trash_type: str
    confidence: float
    position: Dict[str, float]
    confirmed_stamp_sec: float
    frames: List[SnapshotFrame] = field(default_factory=list)
```

`/confirmed_trash` 한 건에 대해 pending 상태로 들고 있을 정보를 묶은 class다.

`field(default_factory=list)`는 각 request마다 독립적인 list를 만들기 위해 사용한다. Python에서 기본값으로 `[]`를 직접 넣으면 여러 객체가 같은 list를 공유할 수 있다.

### `TrashSnapshotRecorder(Node)`

```python
class TrashSnapshotRecorder(Node):
```

ROS2 Python node class다. `Node`를 상속하면 `create_subscription`, `create_publisher`, `create_timer`, `get_logger` 같은 ROS2 기능을 사용할 수 있다.

### `_on_confirmed_trash`

`/confirmed_trash`가 들어오면 실행되는 callback이다.

여기서는 바로 이미지를 저장하지 않는다. 먼저 `TRASH_TYPE:trash_id`를 파싱하고 pending 요청만 등록한다.

```text
/confirmed_trash 수신
  -> class_id에서 trash_type, trash_id 파싱
  -> pending[trash_id]에 요청 저장
  -> 이후 image callback에서 frame 수집
```

### `_on_image`

RGB image가 들어올 때마다 실행되는 callback이다.

```python
if not self.pending:
    return
```

대기 중인 snapshot 요청이 없으면 이미지를 변환하지 않는다. 매 프레임 OpenCV 변환은 비용이 있으므로 필요한 순간에만 처리한다.

```python
image = self.bridge.imgmsg_to_cv2(msg, desired_encoding="bgr8")
```

ROS Image를 OpenCV BGR image로 바꾼다.

```python
frame = SnapshotFrame(image=image.copy(), stamp_sec=stamp_sec)
```

`image.copy()`를 쓰는 이유는 callback 이후에도 해당 frame을 안정적으로 보관하기 위해서다.

### `_finalize_snapshot`

3장이 모이면 가운데 frame을 고르고 JPEG로 변환한다.

```text
select_middle_frame
  -> encode_jpeg
  -> save_jpeg_bytes
  -> /trash_snapshots publish
```

`/trash_snapshots` payload 예:

```json
{
  "trash_id": "trash_20260519_duri_000001",
  "trash_type": "BOTTLE_CAP",
  "confidence": 0.85,
  "position": {"x": 2.0, "y": 0.0, "z": 0.0},
  "jpeg_size_bytes": 12345,
  "debug_image_path": "/tmp/trashbot_snapshots/trash_20260519_duri_000001_....jpg"
}
```

### `_cleanup_expired_requests`

RGB frame이 들어오지 않으면 pending 요청이 계속 남을 수 있다. 이 timer는 1초마다 오래된 요청을 정리한다.

```text
/confirmed_trash는 들어왔는데
RGB image가 안 들어옴
  -> pending_timeout_sec 이후 요청 제거
  -> warn 로그 출력
```

## 빌드 주의 사항

`trashbot_perception` 패키지의 launch 파일을 삭제하거나 이름을 바꾼 적이 있으면, `build/` 폴더 안에 예전 symlink가 남아 빌드가 실패할 수 있다.

증상:

```text
error: can't copy '.../build/trashbot_perception/launch/realsense_stream_splitter.launch.py':
doesn't exist or not a regular file
```

이 에러는 새 snapshot 코드의 문법 문제가 아니라 generated build/install 캐시 문제다.

정리 후 다시 빌드:

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws

rm -rf build/trashbot_perception install/trashbot_perception log

source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_perception

source install/setup.bash
ros2 pkg executables trashbot_perception | grep snapshot
```

기대 결과:

```text
trashbot_perception trash_snapshot_recorder
```

## 테스트 방법

### 1. 유틸 단독 테스트

RealSense 없이 `trash_snapshot.py` 유틸만 확인하는 smoke test다.

```bash
cd /home/ssafy/turtle/S14P31C205

source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

python3 - <<'PY'
import numpy as np

from trashbot_perception.trash_snapshot import (
    SnapshotFrame,
    build_snapshot_filename,
    encode_jpeg,
    save_jpeg_bytes,
    select_middle_frame,
)

frames = [
    SnapshotFrame(np.full((480, 640, 3), 30, dtype=np.uint8), 1.0),
    SnapshotFrame(np.full((480, 640, 3), 120, dtype=np.uint8), 1.1),
    SnapshotFrame(np.full((480, 640, 3), 220, dtype=np.uint8), 1.2),
]

selected = select_middle_frame(frames)
jpeg = encode_jpeg(selected.image, quality=85)
filename = build_snapshot_filename("trash_dummy_test", selected.stamp_sec)
path = save_jpeg_bytes(jpeg, "/tmp/trashbot_snapshots", filename)

print(f"selected_stamp={selected.stamp_sec}")
print(f"jpeg_bytes={len(jpeg)}")
print(f"saved_path={path}")
PY
```

기대 출력:

```text
selected_stamp=1.1
jpeg_bytes=...
saved_path=/tmp/trashbot_snapshots/trash_dummy_test_1100.jpg
```

### 2. 빠른 연동 테스트: mock `/confirmed_trash`

YOLO가 실제 쓰레기를 탐지하지 않아도 snapshot recorder가 정상 동작하는지 확인하는 방법이다.

터미널 1: RealSense camera 또는 AI pipeline 실행

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch trashbot_perception ai_pipeline.launch.py
```

터미널 2: snapshot metadata 확인

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic echo /trash_snapshots
```

터미널 3: mock confirmed trash 발행

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic pub --once /confirmed_trash vision_msgs/msg/Detection3DArray "
header:
  frame_id: map
detections:
- header:
    frame_id: map
  results:
  - hypothesis:
      class_id: 'BOTTLE_CAP:trash_snapshot_mock_0001'
      score: 0.91
    pose:
      pose:
        orientation:
          w: 1.0
  bbox:
    center:
      position:
        x: 1.2
        y: 3.4
        z: 0.0
      orientation:
        w: 1.0
    size:
      x: 0.1
      y: 0.1
      z: 0.1
"
```

성공 로그:

```text
snapshot capture 대기: trash_id=trash_snapshot_mock_0001 type=BOTTLE_CAP conf=0.910
snapshot capture 완료: trash_id=trash_snapshot_mock_0001 type=BOTTLE_CAP jpeg=...B path=/tmp/trashbot_snapshots/...
```

### 3. 실제 RealSense/YOLO 감지 테스트

이 테스트는 실제 카메라 앞에 쓰레기를 두고 YOLO 탐지부터 snapshot 저장까지 전체 흐름을 확인한다.

중요:

```text
카메라 앞에 모델이 인식할 수 있는 쓰레기가 있어야 한다.
```

처음에는 담배꽁초보다 페트병이나 병뚜껑으로 테스트한다. 담배꽁초는 작아서 `imgsz=1024`에서도 가까운 거리에서만 안정적으로 잡힐 수 있다.

상세한 Jetson RealSense/YOLO 테스트 순서, Nav2 없이 static TF로 테스트하는 방법, debug snapshot 저장 경로 정책은 5.2B 문서에 정리한다.

```text
edge/jetson/docs/ai/phase5_2B_Detection_Aware_Snapshot_Selector.md
```

기본 AI pipeline 실행 예:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.15 \
  no_display:=false \
  enable_snapshot:=true
```

주요 topic 확인:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic list | grep -E 'detected|confirmed|snapshot|camera'
```

기대 topic:

```text
/camera/camera/color/image_raw
/confirmed_trash
/detected_objects
/detected_objects_map
/trash_snapshots
```

confirmed trash 확인:

```bash
ros2 topic echo /confirmed_trash
```

snapshot metadata 확인:

```bash
ros2 topic echo /trash_snapshots
```

저장 파일 확인:

```bash
watch -n 1 'ls -lh /tmp/trashbot_snapshots'
```

전체 성공 기준:

```text
/confirmed_trash에 TRASH_TYPE:trash_id 형식 메시지가 나옴
trash_snapshot_recorder 로그에 snapshot capture 완료가 나옴
/trash_snapshots에 JSON metadata가 나옴
/tmp/trashbot_snapshots에 jpg 파일이 생성됨
```

실패 상황별 확인:

| 증상 | 확인할 것 |
|---|---|
| `/confirmed_trash`가 안 나옴 | YOLO 탐지, `/detected_objects_map`, trash_aggregator threshold 확인 |
| snapshot 대기 로그는 나오는데 완료가 안 나옴 | `/camera/camera/color/image_raw`가 들어오는지 확인 |
| jpg 파일이 없음 | `snapshot_save_debug_image:=true`, `/tmp/trashbot_snapshots` 권한 확인 |
| `/trash_snapshots`가 안 나옴 | `trash_snapshot_recorder`가 실행 중인지 확인 |
