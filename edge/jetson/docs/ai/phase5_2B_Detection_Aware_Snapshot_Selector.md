# Phase 5.2B: Detection-aware Snapshot Selector

날짜: 2026-05-19  
범위: snapshot frame selection 고도화  
패키지: `trashbot_perception`

## 목표

5.2A는 `/confirmed_trash` 이후 RGB frame 3장을 모아 가운데 frame을 저장한다. 5.2B는 여기에 "해당 쓰레기가 실제로 다시 보이는 frame인지"를 확인하는 단계를 추가한다.

목표 흐름:

```text
/confirmed_trash 수신
  -> target trash_type, map position 저장
  -> /detected_objects_map을 짧은 시간 감시
  -> 같은 class + 가까운 position detection이 3회 확인되면
  -> 그 detection과 시간상 가까운 RGB frame 후보 3장 중 가운데 frame 저장
```

즉 5.2B는 "3장 모두에서 쓰레기가 발견되면 가운데 장만 업로드"하는 아이디어를 ROS2 pipeline에 맞게 구현하는 단계다.

## 5.2A와 차이

| 항목 | 5.2A | 5.2B |
|---|---|---|
| Trigger | `/confirmed_trash` | `/confirmed_trash` |
| Frame 선택 | trigger 이후 RGB 3장 | 같은 쓰레기가 다시 탐지된 frame 후보 3장 |
| Detection 재확인 | 없음 | 있음 |
| 장점 | 단순하고 빠름 | 사진과 trash_id 연관성이 높음 |
| 단점 | 사진에 쓰레기가 작거나 없을 가능성 | timestamp/detection 매칭 로직 필요 |


## 구현 파일

```text
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/trash_snapshot_recorder.py
edge/jetson/ros2_ws/src/trashbot_perception/launch/ai_pipeline.launch.py
edge/jetson/ros2_ws/src/trashbot_perception/setup.py
```

| 파일 | 역할 |
|---|---|
| `trash_snapshot_recorder.py` | ROS2 topic 구독/발행을 담당하는 node |
| `ai_pipeline.launch.py` | AI pipeline 실행 시 snapshot recorder를 함께 실행 |
| `setup.py` | `trash_snapshot_recorder` console script 등록 |

## 구현 파일별 코드 리뷰

5.2B는 아직 별도 파일이 생기는 단계라기보다, 5.2A에서 만든 `trash_snapshot_recorder.py`를 고도화하는 작업이다.

현재 5.2A 구현은 아래 흐름까지만 처리한다.

```text
/confirmed_trash 수신
  -> RGB frame 3장 수집
  -> 가운데 frame 저장
```

5.2B에서는 여기에 `/detected_objects_map`을 추가로 구독해서 아래 조건을 확인한다.

```text
같은 class
가까운 map position
3회 이상 재탐지
```

### `trash_snapshot_recorder.py`

현재 핵심 class:

```python
class TrashSnapshotRecorder(Node):
```

`TrashSnapshotRecorder`는 ROS2 node다. 현재는 두 topic을 구독한다.

```python
self.image_sub = self.create_subscription(
    Image, self.color_topic, self._on_image, 10
)
self.confirmed_sub = self.create_subscription(
    Detection3DArray, self.confirmed_topic, self._on_confirmed_trash, 10
)
```

의미:

| 코드 | 의미 |
|---|---|
| `Image` | RealSense RGB image message type |
| `self.color_topic` | 기본값 `/camera/camera/color/image_raw` |
| `self._on_image` | RGB frame이 들어올 때 실행되는 callback |
| `Detection3DArray` | 여러 3D detection을 담는 message type |
| `self.confirmed_topic` | 기본값 `/confirmed_trash` |
| `self._on_confirmed_trash` | 쓰레기가 확정되었을 때 실행되는 callback |

5.2B에서 추가될 subscription:

```python
self.detection_sub = self.create_subscription(
    Detection3DArray,
    self.detection_topic,
    self._on_detection_map,
    10,
)
```

의미:

| 코드 | 의미 |
|---|---|
| `self.detection_topic` | 기본값 `/detected_objects_map` |
| `_on_detection_map` | map 좌표계 detection이 들어올 때 실행될 callback |
| 목적 | confirmed trash와 같은 class/가까운 위치인지 확인 |

#### `ConfirmedTrashSnapshotRequest`

현재 5.2A:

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

이 객체는 `/confirmed_trash` 1건에 대해 snapshot을 기다리는 pending request다.

5.2B에서는 여기에 detection-aware 상태를 추가하는 방식이 자연스럽다.

예상 확장:

```python
@dataclass
class ConfirmedTrashSnapshotRequest:
    trash_id: str
    trash_type: str
    confidence: float
    position: Dict[str, float]
    confirmed_stamp_sec: float
    frames: List[SnapshotFrame] = field(default_factory=list)
    detection_hits: int = 0
    candidate_frames: List[SnapshotFrame] = field(default_factory=list)
```

추가 필드 의미:

| 필드 | 의미 |
|---|---|
| `detection_hits` | 같은 쓰레기로 다시 확인된 횟수 |
| `candidate_frames` | 재탐지가 확인된 시점 근처의 RGB frame 후보 |

#### `_on_confirmed_trash`

현재 역할:

```text
/confirmed_trash 수신
  -> class_id 파싱
  -> trash_type, trash_id 추출
  -> pending[trash_id] 등록
```

5.2B에서도 trigger는 그대로 `/confirmed_trash`다. 차이점은 이 시점에 바로 frame 3장을 모아 끝내지 않고, `/detected_objects_map`에서 같은 쓰레기가 다시 보이는지 기다릴 수 있다는 점이다.

#### `_on_image`

현재 역할:

```text
pending request가 있으면
  -> RGB image를 OpenCV image로 변환
  -> request.frames에 추가
  -> 3장 모이면 middle frame 저장
```

5.2B에서는 두 가지 선택지가 있다.

```text
옵션 1:
  계속 최신 RGB frame cache만 갱신
  detection hit가 들어온 순간 최신 frame을 candidate로 저장

옵션 2:
  현재처럼 pending 중 RGB frame을 계속 모음
  detection hit가 확인된 시점에 가까운 frame만 후보로 사용
```

초기 구현은 옵션 1이 단순하다.

예상 구조:

```python
self.latest_frame: Optional[SnapshotFrame] = None

def _on_image(self, msg: Image) -> None:
    image = self.bridge.imgmsg_to_cv2(msg, desired_encoding="bgr8")
    self.latest_frame = SnapshotFrame(image=image.copy(), stamp_sec=stamp_sec)
```

그리고 `_on_detection_map`에서 같은 쓰레기가 보이면 `latest_frame`을 candidate로 저장한다.

#### `_on_detection_map`

5.2B에서 새로 추가될 핵심 callback이다.

예상 역할:

```text
/detected_objects_map 수신
  -> pending request가 없으면 종료
  -> 각 detection의 class/position 확인
  -> pending request의 trash_type/position과 비교
  -> 같은 쓰레기로 판단되면 detection_hits 증가
  -> latest RGB frame을 candidate_frames에 저장
  -> candidate 3장 모이면 middle frame 저장
```

예상 코드 흐름:

```python
def _on_detection_map(self, msg: Detection3DArray) -> None:
    if not self.pending or self.latest_frame is None:
        return

    for request in self.pending.values():
        for det in msg.detections:
            if self._matches_request(request, det):
                request.detection_hits += 1
                request.candidate_frames.append(self.latest_frame)
                if request.detection_hits >= self.required_detection_hits:
                    self._finalize_snapshot(request, mode="detection_aware")
```

#### `_matches_request`

5.2B에서 추가하면 좋은 helper 함수다.

예상 역할:

```text
1. detection class 읽기
2. confirmed trash_type과 같은 class인지 확인
3. detection 위치와 confirmed 위치 사이 거리 계산
4. match_distance_m 이내이면 True
```

예상 코드:

```python
def _matches_request(self, request, det) -> bool:
    det_type = self._normalize_detection_class(det)
    if det_type != request.trash_type:
        return False

    pos = det.bbox.center.position
    distance = math.sqrt(
        (pos.x - request.position["x"]) ** 2
        + (pos.y - request.position["y"]) ** 2
        + (pos.z - request.position["z"]) ** 2
    )
    return distance <= self.match_distance_m
```

#### `_finalize_snapshot`

현재 5.2A는 `request.frames`에서 가운데 frame을 선택한다.

5.2B에서는 mode에 따라 선택 대상이 달라진다.

```text
5.2A:
  request.frames 중 가운데 frame

5.2B:
  request.candidate_frames 중 가운데 frame
```

metadata에도 selection 정보를 추가한다.

```python
event = {
    "trash_id": request.trash_id,
    "selection_mode": "detection_aware",
    "detection_hits": request.detection_hits,
    "match_distance_m": self.match_distance_m,
}
```

### `ai_pipeline.launch.py`

현재 `ai_pipeline.launch.py`는 `enable_snapshot:=true`일 때 `trash_snapshot_recorder`를 함께 실행한다.

현재 구조:

```python
DeclareLaunchArgument(
    "enable_snapshot",
    default_value="true",
)
```

5.2B에서는 detection-aware 관련 launch argument를 추가한다.

예상 추가:

```python
DeclareLaunchArgument(
    "enable_detection_aware_selection",
    default_value="false",
)
DeclareLaunchArgument(
    "detection_topic",
    default_value="/detected_objects_map",
)
DeclareLaunchArgument(
    "match_distance_m",
    default_value="0.5",
)
DeclareLaunchArgument(
    "required_detection_hits",
    default_value="3",
)
```

그리고 `Node(parameters=[...])`에 넘긴다.

```python
"enable_detection_aware_selection": _as_bool(...),
"detection_topic": LaunchConfiguration("detection_topic").perform(context),
"match_distance_m": float(...),
"required_detection_hits": int(...),
```

### `setup.py`

현재 `setup.py`에는 `trash_snapshot_recorder`가 console script로 등록되어 있다.

```python
'trash_snapshot_recorder = trashbot_perception.trash_snapshot_recorder:main',
```

5.2B를 같은 node 안에 구현한다면 `setup.py`는 추가 수정이 필요 없다. 별도 node로 분리할 경우에만 새 console script를 추가한다.

초기 권장:

```text
별도 node를 만들지 말고 trash_snapshot_recorder 안에 옵션으로 구현
```

이유:

```text
이미 /confirmed_trash, RGB frame, snapshot 저장 책임이 모여 있음
5.2B는 frame 선택 전략만 바꾸는 기능
launch와 테스트가 단순함
```


## 추가 구독 topic

```text
/detected_objects_map
```

`/detected_objects_map`은 map 좌표계로 변환된 detection이다. `/confirmed_trash`와 같은 좌표계에서 비교할 수 있으므로, 같은 쓰레기인지 판단하기에 적합하다.

## 추가 parameter 후보

| Parameter | 기본값 후보 | 의미 |
|---|---:|---|
| `enable_detection_aware_selection` | `false` | 5.2B 로직 사용 여부 |
| `detection_topic` | `/detected_objects_map` | 재확인할 detection topic |
| `match_distance_m` | `0.5` | 같은 쓰레기로 볼 map 거리 threshold |
| `required_detection_hits` | `3` | 같은 쓰레기가 몇 번 다시 보여야 하는지 |
| `selection_timeout_sec` | `3.0` | 재확인 실패 시 포기할 시간 |

## matching 기준

confirmed trash:

```text
trash_type: BOTTLE_CAP
position: x=2.0, y=0.0, z=0.0
```

새 detection:

```text
class_id: BOTTLE_CAP
position: x=2.1, y=0.1, z=0.0
```

판정:

```text
class가 같음
거리 <= match_distance_m
  -> 같은 쓰레기 후보로 인정
```

거리 계산:

```text
sqrt((x1 - x2)^2 + (y1 - y2)^2 + (z1 - z2)^2)
```

## 구현 단위

1. `trash_snapshot_recorder.py`에 `/detected_objects_map` subscription 추가
2. pending request에 detection 후보 frame 목록 추가
3. confirmed trash의 `trash_type`, `position`과 새 detection을 비교
4. class가 같고 거리 threshold 이내면 hit로 인정
5. hit 3개가 쌓이면 가운데 후보 frame 선택
6. 실패 시 5.2A 방식으로 fallback할지, snapshot을 버릴지 정책 결정

## 권장 fallback 정책

초기 구현에서는 detection-aware mode를 옵션으로 둔다.

```text
enable_detection_aware_selection=false
  기본값은 5.2A 유지

enable_detection_aware_selection=true
  5.2B 시도
  timeout 안에 3회 재탐지 실패하면 warn 로그를 남기고 5.2A fallback 사용
```

fallback을 두는 이유는 실제 로봇 테스트 중 detection-aware 조건이 너무 빡빡하면 이미지 업로드가 전혀 안 될 수 있기 때문이다. 운영 안정성을 위해 처음에는 "더 좋은 frame을 찾되, 실패하면 기본 snapshot은 남기는" 쪽이 낫다.

## 예상 metadata 확장

5.2A `/trash_snapshots` metadata에 selection 정보를 추가한다.

```json
{
  "trash_id": "trash_20260519_duri_000001",
  "trash_type": "BOTTLE_CAP",
  "selection_mode": "detection_aware",
  "detection_hits": 3,
  "match_distance_m": 0.5,
  "jpeg_size_bytes": 12345,
  "debug_image_path": "/tmp/trashbot_snapshots/trash_20260519_duri_000001_....jpg"
}
```

fallback이 발생한 경우:

```json
{
  "trash_id": "trash_20260519_duri_000001",
  "selection_mode": "fallback_middle_frame",
  "detection_hits": 1,
  "fallback_reason": "selection_timeout"
}
```

## 테스트 계획

### 1. mock detection-aware 테스트

실제 YOLO 없이 `/confirmed_trash`와 `/detected_objects_map`을 사람이 발행해서 matching 로직을 확인한다.

```text
1. trash_snapshot_recorder 실행
2. mock /confirmed_trash 발행
3. 같은 class + 가까운 position의 /detected_objects_map 3회 발행
4. /trash_snapshots metadata 확인
```

성공 기준:

```text
selection_mode=detection_aware
detection_hits=3
snapshot capture 완료
jpg 파일 생성
```

### 2. RealSense/YOLO 실제 테스트

실제 카메라 앞에 페트병 또는 병뚜껑을 두고 확인한다.

```text
1. ai_pipeline.launch.py 실행
2. /detected_objects_map 확인
3. /confirmed_trash 확인
4. 같은 위치 detection 3회 재확인
5. snapshot 저장 확인
```

담배꽁초는 작아서 5.2B 첫 테스트 대상으로는 적합하지 않다. 먼저 페트병/병뚜껑으로 matching 조건을 안정화한 뒤 테스트한다.

## Jetson RealSense/YOLO 테스트 절차

이 절차는 Jetson에 연결된 RealSense로 실제 YOLO 탐지부터 snapshot 저장까지 확인하는 방법이다.

5.2B가 아직 구현 전이라면 현재는 `selection_mode=detection_aware`까지는 나오지 않는다. 대신 아래를 확인한다.

```text
5.2A 현재 확인:
  /confirmed_trash 발생
  snapshot capture 완료
  /trash_snapshots 발행
  /tmp/trashbot_snapshots/*.jpg 생성

5.2B 구현 후 추가 확인:
  /detected_objects_map에서 같은 class + 가까운 위치 3회 확인
  /trash_snapshots에 selection_mode=detection_aware 포함
```

### 0. 테스트 전 준비

Jetson에서 작업한다고 가정한다.

터미널이 정말 Jetson인지 먼저 확인한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
```

ROS 환경 source:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
```

빌드 캐시 문제로 패키지가 안 잡히면 아래처럼 정리 후 재빌드한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws

rm -rf build/trashbot_perception install/trashbot_perception log

source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_perception
source install/setup.bash
```

실행 파일 확인:

```bash
ros2 pkg executables trashbot_perception | grep snapshot
```

기대 결과:

```text
trashbot_perception trash_snapshot_recorder
```

### 1. RealSense 장치 인식 확인

RealSense가 Jetson OS에서 보이는지 확인한다.

```bash
lsusb | grep -i realsense
lsusb | grep -i intel
```

D435i가 정상 인식되면 아래처럼 보인다.

```text
Bus 002 Device 004: ID 8086:0b3a Intel Corp. Intel(R) RealSense(TM) Depth Camera 435i
```

`lsusb`에 RealSense가 보이면 USB 연결 자체는 된 것이다.

더 자세한 장치 확인:

```bash
rs-enumerate-devices
```

기대 출력 예:

```text
Device info:
    Name                          : Intel RealSense D435I
    Serial Number                 : ...
    Firmware Version              : ...
```

만약 `lsusb`에는 보이는데 `rs-enumerate-devices`에서 안 잡히면 librealsense/권한/커널 모듈 문제일 수 있다.

### 2. RealSense ROS driver 실행

RealSense가 USB로 연결되어 있어도 ROS topic은 자동으로 생기지 않는다. `realsense2_camera` driver node를 실행해야 `/camera/...` topic이 생긴다.

먼저 패키지가 있는지 확인한다.

```bash
ros2 pkg list | grep realsense
```

기대 결과:

```text
realsense2_camera
realsense2_camera_msgs
```

RealSense ROS driver 실행:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch realsense2_camera rs_launch.py \
  rgb_camera.color_profile:=1280x720x30 \
  depth_module.depth_profile:=848x480x30 \
  align_depth.enable:=true \
  pointcloud.enable:=true
```

옵션 의미:

| 옵션 | 의미 |
|---|---|
| `rgb_camera.color_profile:=1280x720x30` | RGB image를 1280x720, 30FPS로 publish |
| `depth_module.depth_profile:=848x480x30` | Depth image를 848x480, 30FPS로 publish |
| `align_depth.enable:=true` | depth를 color 기준으로 정렬 |
| `pointcloud.enable:=true` | pointcloud topic 생성 |

주의:

```text
No RealSense devices were found!
```

이 로그가 나오면 ROS driver는 실행됐지만 카메라 장치를 잡지 못한 것이다. 이때는 `lsusb`, `rs-enumerate-devices`, 기존 카메라 프로세스 점유 여부를 다시 확인한다.

기존 프로세스 확인:

```bash
ps aux | grep -E 'realsense|rs_launch|camera'
```

### 3. RealSense topic 확인

RealSense가 연결되어 있는지 확인한다.

```bash
ros2 topic list | grep -E 'camera|image_raw|points'
```

이미 camera driver가 떠 있다면 기대 topic 예시는 아래와 같다.

```text
/camera/camera/color/image_raw
/camera/camera/color/camera_info
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/depth/color/points
```

아무것도 나오지 않으면 RealSense driver나 camera launch가 먼저 떠야 한다.

### 4. Nav2 없이 카메라 단독으로 테스트하는 경우

Nav2, SLAM, localization이 실행 중이 아니면 `map` frame이 없을 수 있다. 이때 `detection_transformer`는 아래처럼 실패한다.

```text
TF lookup 실패: camera_color_optical_frame → map
"map" passed to lookupTransform argument target_frame does not exist.
```

카메라 단독 테스트에서는 임시로 아래처럼 둔다.

```text
map == camera_color_optical_frame
```

즉 카메라 좌표계를 map처럼 사용하는 테스트용 static TF를 띄운다.

실행:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run tf2_ros static_transform_publisher \
  --x 0 --y 0 --z 0 \
  --roll 0 --pitch 0 --yaw 0 \
  --frame-id map \
  --child-frame-id camera_color_optical_frame
```

성공 로그:

```text
Spinning until stopped - publishing transform
from 'map' to 'camera_color_optical_frame'
```

이 터미널은 계속 켜둔다.

주의:

```text
이 static TF는 테스트용이다.
실제 로봇에서는 map -> odom -> base_link -> camera_link -> camera_color_optical_frame 흐름이 필요하다.
```

Nav2 없이 테스트할 때 전체 실행 순서:

```text
1. RealSense driver 실행
2. 임시 static TF 실행
3. AI pipeline 실행
4. /detected_objects_map 확인
5. /confirmed_trash 확인
6. /trash_snapshots 확인
7. 저장 jpg 확인
```

### 5. Snapshot 저장 경로 정책

기본 저장 경로는 아래다.

```text
/tmp/trashbot_snapshots
```

`/tmp`를 기본값으로 둔 이유는 snapshot JPEG가 최종 보관용 파일이 아니라 debug용 임시 산출물이기 때문이다.

실제 목표 흐름:

```text
snapshot capture
  -> JPEG bytes 생성
  -> S3 업로드
  -> image_url만 서버로 전송
```

즉 Jetson 로컬에 jpg를 오래 쌓아두는 것이 목적이 아니다.

`/tmp` 기본값의 장점:

```text
프로젝트 git 폴더를 더럽히지 않음
테스트 이미지가 실수로 커밋될 가능성이 낮음
임시 파일이라는 의도가 명확함
운영에서 오래 보관하지 않는다는 정책과 잘 맞음
```

단점:

```text
재부팅하면 지워질 수 있음
VS Code SSH 프로젝트 탐색기에서 바로 안 보일 수 있음
테스트 결과를 팀원에게 공유하기는 불편함
```

VS Code SSH에서 바로 확인하고 싶으면 실행 시 `snapshot_dir`를 프로젝트 내부로 바꾼다.

```bash
mkdir -p /home/jetson/S14P31C205/debug_snapshots
```

테스트 중 추천 경로:

```text
/home/jetson/S14P31C205/debug_snapshots
```

기본 추천:

```text
운영/임시 debug:
  /tmp/trashbot_snapshots

사람이 직접 확인하는 테스트:
  /home/jetson/S14P31C205/debug_snapshots
```

### 6. AI pipeline 실행

터미널 1에서 실행한다.

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.15 \
  no_display:=false \
  enable_snapshot:=true \
  snapshot_dir:=/home/jetson/S14P31C205/debug_snapshots
```

중요:

```text
ai_pipeline.launch.py의 realsense_3d_publisher는 RealSense ROS topic을 구독해서 YOLO/3D 탐지를 수행한다.
따라서 /camera/camera/color/image_raw 와 aligned depth topic이 먼저 살아 있어야 한다.
```

옵션 의미:

| 옵션 | 의미 |
|---|---|
| `imgsz:=1024` | 작은 쓰레기 탐지를 위해 YOLO 입력 크기 1024 사용 |
| `conf:=0.15` | 낮은 confidence도 확인하기 위한 테스트용 threshold |
| `no_display:=false` | OpenCV detection 화면 표시 |
| `enable_snapshot:=true` | `trash_snapshot_recorder` 함께 실행 |
| `snapshot_dir:=.../debug_snapshots` | VS Code SSH에서 확인하기 쉬운 프로젝트 내부 저장 경로 |

기대 로그:

```text
[trash_snapshot_recorder]: trash_snapshot_recorder 시작: /confirmed_trash + /camera/camera/color/image_raw -> /trash_snapshots ...
[trash_aggregator]: trash_aggregator 시작: /detected_objects_map → /confirmed_trash ...
```

5.2B 구현 후에는 아래처럼 실행할 수 있게 만드는 것이 목표다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.15 \
  no_display:=false \
  enable_snapshot:=true \
  snapshot_dir:=/home/jetson/S14P31C205/debug_snapshots \
  enable_detection_aware_selection:=true \
  detection_topic:=/detected_objects_map \
  match_distance_m:=0.5 \
  required_detection_hits:=3
```

### 7. 탐지할 쓰레기 배치

실제 YOLO 테스트는 카메라 앞에 인식 가능한 쓰레기가 있어야 한다.

추천 순서:

```text
1. 페트병
2. 병뚜껑
3. 담배꽁초
```

담배꽁초는 작아서 첫 테스트 대상으로는 어렵다. snapshot 기능 자체가 잘 되는지 확인하려면 페트병이나 병뚜껑부터 둔다.

### 8. topic 확인

터미널 2에서 topic 목록을 확인한다.

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic list | grep -E 'detected|confirmed|snapshot|camera'
```

기대 topic:

```text
/camera/camera/color/image_raw
/detected_objects
/detected_objects_map
/confirmed_trash
/trash_snapshots
```

`/detected_objects`는 detector가 직접 내는 topic이고, `/detected_objects_map`은 map 좌표계로 변환된 detection이다.

### 9. `/detected_objects_map` 확인

터미널 3:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic echo /detected_objects_map
```

기대 출력 예:

```yaml
header:
  frame_id: map
detections:
- results:
  - hypothesis:
      class_id: bottle_cap
      score: 0.82
  bbox:
    center:
      position:
        x: 1.95
        y: 0.04
        z: 0.0
```

여기서 확인할 것:

```text
frame_id가 map인지
class_id가 예상 쓰레기인지
position이 계속 비슷한지
```

5.2B는 이 topic을 보고 같은 쓰레기가 다시 보이는지 판단한다.

### 10. `/confirmed_trash` 확인

터미널 4:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic echo /confirmed_trash
```

기대 출력 예:

```yaml
header:
  frame_id: map
detections:
- results:
  - hypothesis:
      class_id: BOTTLE_CAP:trash_20260519_duri_000001
      score: 0.85
  bbox:
    center:
      position:
        x: 2.0
        y: 0.0
        z: 0.0
```

`class_id`가 아래 형식이어야 한다.

```text
TRASH_TYPE:trash_id
```

예:

```text
BOTTLE_CAP:trash_20260519_duri_000001
```

이 메시지가 나와야 snapshot trigger가 걸린다.

### 11. `/trash_snapshots` 확인

터미널 5:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic echo /trash_snapshots
```

현재 5.2A 기대 출력:

```yaml
data: '{"trash_id": "trash_20260519_duri_000001", "trash_type": "BOTTLE_CAP", "confidence": 0.85, "position": {"x": 2.0, "y": 0.0, "z": 0.0}, "confirmed_stamp_sec": 1779..., "captured_stamp_sec": 1779..., "jpeg_size_bytes": 12345, "debug_image_path": "/tmp/trashbot_snapshots/trash_20260519_duri_000001_....jpg", "image_topic": "/camera/camera/color/image_raw"}'
```

5.2B 구현 후 기대 출력:

```yaml
data: '{"trash_id": "trash_20260519_duri_000001", "trash_type": "BOTTLE_CAP", "selection_mode": "detection_aware", "detection_hits": 3, "match_distance_m": 0.5, "jpeg_size_bytes": 12345, "debug_image_path": "/tmp/trashbot_snapshots/trash_20260519_duri_000001_....jpg"}'
```

### 12. 저장된 jpg 확인

터미널 6:

```bash
watch -n 1 'ls -lh /home/jetson/S14P31C205/debug_snapshots'
```

기본 `/tmp` 경로를 사용했다면:

```bash
watch -n 1 'ls -lh /tmp/trashbot_snapshots'
```

기대 출력 예:

```text
-rw-rw-r-- 1 jetson jetson 128K May 19 14:10 trash_20260519_duri_000001_1779171000123.jpg
```

파일 타입 확인:

```bash
file /home/jetson/S14P31C205/debug_snapshots/*.jpg
```

기대 결과:

```text
/home/jetson/S14P31C205/debug_snapshots/trash_20260519_duri_000001_1779171000123.jpg: JPEG image data
```

GUI가 가능하면 이미지 열어서 실제 쓰레기가 찍혔는지도 확인한다.

```bash
xdg-open /home/jetson/S14P31C205/debug_snapshots/trash_20260519_duri_000001_1779171000123.jpg
```

SSH 환경에서 GUI가 안 되면 `scp`로 노트북에 가져와 확인한다.

### 13. 성공 기준

5.2A 현재 성공 기준:

```text
/detected_objects_map에 탐지가 나온다
/confirmed_trash에 TRASH_TYPE:trash_id가 나온다
trash_snapshot_recorder 로그에 snapshot capture 완료가 나온다
/trash_snapshots에 metadata가 나온다
/tmp/trashbot_snapshots에 jpg가 생성된다
```

5.2B 구현 후 성공 기준:

```text
/confirmed_trash 수신 후
/detected_objects_map에서 같은 class + 가까운 위치가 3회 확인된다
snapshot capture 완료 로그에 detection-aware 선택 여부가 표시된다
/trash_snapshots metadata에 selection_mode=detection_aware가 포함된다
detection_hits=3이 포함된다
```

### 14. 자주 막히는 경우

| 증상 | 원인 후보 | 확인 |
|---|---|---|
| 노트북에서 `/home/jetson/...` source 실패 | 노트북 터미널에서 Jetson 경로를 사용함 | `whoami`, `hostname` 확인 |
| `No RealSense devices were found!` | ROS driver가 RealSense 장치를 못 잡음 | `lsusb`, `rs-enumerate-devices`, 기존 카메라 프로세스 확인 |
| `/camera/...` topic이 안 나옴 | RealSense ROS driver가 안 떠 있음 | `ros2 launch realsense2_camera rs_launch.py ...` 실행 |
| `/detected_objects_map`이 안 나옴 | YOLO 탐지 실패 또는 TF 변환 실패 | detection 화면, `/detected_objects`, TF 로그 확인 |
| 같은 물체에 class box가 여러 개 뜸 | 낮은 `conf`에서 클래스별 후보가 함께 살아남음 | `agnostic_nms:=true` 기본값 확인 |
| `/confirmed_trash`가 안 나옴 | 같은 쓰레기가 confirm threshold만큼 누적되지 않음 | 물체를 더 오래/가깝게 보여주기 |
| snapshot 대기 로그만 나오고 완료가 안 나옴 | RGB image topic이 안 들어옴 | `ros2 topic hz /camera/camera/color/image_raw` |
| jpg가 저장되지 않음 | debug 저장 비활성화 또는 경로 권한 문제 | `snapshot_save_debug_image:=true`, `/tmp/trashbot_snapshots` 확인 |
| 5.2B에서 detection_hits가 안 쌓임 | class normalization 또는 distance threshold 문제 | class_id 형식, `match_distance_m` 조정 |

### 13. Jetson PyTorch/Ultralytics 문제

`No module named 'ultralytics'`, `cv_bridge`의 `_ARRAY_API not found`, `The NVIDIA driver on your system is too old` 같은 Jetson Python runtime 문제는 5.2B만의 문제가 아니라 Jetson AI 실행 환경 문제다.

자세한 정리와 복구 절차는 아래 문서를 본다.

```text
edge/jetson/docs/ai/Jetson_AI_Runtime_Troubleshooting.md
```

주요 확인 포인트:

```text
ros2 launch entrypoint가 /usr/bin/python3인지 확인
numpy는 cv_bridge 호환을 위해 1.x 유지
torch는 일반 PC용 wheel이 아니라 Jetson용 wheel 설치
ultralytics는 torch를 덮어쓰지 않게 --no-deps로 설치
```

## 성공 기준

```text
/confirmed_trash 수신 후
/detected_objects_map에서 같은 class + 가까운 위치 3회 확인
snapshot capture 완료 로그에 detection-aware 선택 여부 표시
/tmp/trashbot_snapshots에 jpg 생성
/trash_snapshots metadata에 selection_mode=detection_aware 포함
```

## 구현 시 주의점

### timestamp 동기화

RGB image와 detection은 완전히 같은 callback에서 나오지 않을 수 있다. 초기 구현에서는 아주 엄밀한 sync보다 "최근 RGB frame"을 후보 frame으로 쓰는 방식이 현실적이다.

추후 필요하면 `message_filters`의 approximate time sync를 검토한다.

### class name 형식

`/confirmed_trash`는 `BOTTLE_CAP:trash_id` 형식이고, `/detected_objects_map`은 YOLO class 또는 API class가 들어올 수 있다. 비교 전에 class name normalization이 필요하다.

### fallback

처음부터 detection-aware 조건을 강제하면 실제 테스트에서 snapshot이 생성되지 않을 수 있다. 그래서 기본값은 5.2A이고, 5.2B는 옵션으로 켜는 방식이 안전하다.
