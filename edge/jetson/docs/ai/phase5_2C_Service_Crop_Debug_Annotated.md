# Phase 5.2C: Service Crop and Debug Annotated Snapshot

날짜: 2026-05-19  
범위: snapshot image quality refinement  
패키지: `trashbot_perception`

## 목표

5.2C의 목표는 `/confirmed_trash` 시점에 저장하는 이미지를 서비스와 검수 목적에 맞게 나누는 것이다.

5.2A/B에서는 대표 RGB frame을 JPEG로 저장했다.

```text
/confirmed_trash
  -> RGB frame burst
  -> middle frame
  -> full snapshot JPEG
```

5.2C에서는 여기에 YOLO 2D bbox를 연결해서 아래 이미지를 추가로 만든다.

```text
service_crop.jpg
  사용자/서비스용
  bbox, class, confidence 표시 없음
  쓰레기 주변만 여백 있게 crop

debug_crop_annotated.jpg
  관리자/학습데이터 검수용
  crop 안에 bbox, class, confidence 표시
```

## 왜 crop이 필요한가

RealSense RGB 원본은 배경이 많이 들어간다. 사용자는 사진을 보고 쓰레기가 어디 있는지 바로 알아야 하므로, 서비스 이미지는 bbox 주변을 여백 있게 자른 crop이 더 적합하다.

다만 bbox만 딱 자르면 담배꽁초나 병뚜껑처럼 작은 쓰레기는 너무 작게 보인다. 그래서 5.2C crop 정책은 아래처럼 둔다.

```text
object bbox
  -> margin_ratio만큼 주변 여백 추가
  -> min_crop_size보다 작으면 최소 크기 보장
  -> 이미지 경계 밖으로 나가지 않게 clamp
```

현재 기본값:

| 값 | 기본값 | 의미 |
|---|---:|---|
| `snapshot_crop_margin_ratio` | `0.6` | bbox 너비/높이 기준 양쪽 여백 비율 |
| `snapshot_min_crop_size` | `320` | 작은 객체도 보기 좋게 만드는 최소 crop 크기 |
| `snapshot_output_image_size` | `320` | service/debug crop의 최종 정사각형 저장 크기 |

## 전체 흐름

```text
RealSense RGB
  -> realsense_3d_publisher
  -> /detected_objects
  -> /detected_objects_2d

/detected_objects
  -> detection_transformer
  -> /detected_objects_map
  -> trash_aggregator
  -> /confirmed_trash

/confirmed_trash + /camera/camera/color/image_raw + /detected_objects_2d
  -> trash_snapshot_recorder
  -> full snapshot JPEG
  -> service crop JPEG
  -> debug annotated crop JPEG
  -> /trash_snapshots metadata
```

## 구현 파일

```text
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/trash_snapshot.py
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/realsense_3d_publisher.py
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/trash_snapshot_recorder.py
edge/jetson/ros2_ws/src/trashbot_perception/launch/ai_pipeline.launch.py
```

| 파일 | 역할 |
|---|---|
| `trash_snapshot.py` | bbox 확장, crop, annotated crop 생성 유틸 |
| `realsense_3d_publisher.py` | YOLO 결과의 2D bbox metadata를 `/detected_objects_2d`로 발행 |
| `trash_snapshot_recorder.py` | 최신 2D bbox를 사용해 service/debug crop 저장 |
| `ai_pipeline.launch.py` | crop 관련 launch argument와 topic 연결 |

## 코드 리뷰: `trash_snapshot.py`

### `BoundingBox2D`

```python
@dataclass(frozen=True)
class BoundingBox2D:
    x1: int
    y1: int
    x2: int
    y2: int
```

픽셀 좌표계 bbox를 표현한다.

```text
x1, y1: 왼쪽 위
x2, y2: 오른쪽 아래
```

`frozen=True`는 생성 후 값을 바꾸지 않겠다는 뜻이다. bbox는 계산 중 실수로 수정되면 crop 결과가 흔들리므로 immutable하게 두는 편이 안전하다.

### `clamp_bbox`

```python
def clamp_bbox(bbox, image_shape) -> BoundingBox2D:
```

bbox가 이미지 바깥으로 나가지 않게 잘라낸다.

예:

```text
image width = 1280
bbox x2 = 1400
  -> x2 = 1280으로 보정
```

crop은 numpy slicing을 쓰기 때문에 음수나 이미지 크기를 넘는 좌표가 들어가면 의도하지 않은 결과가 나올 수 있다. 그래서 모든 crop 전에 clamp를 거친다.

### `expand_bbox`

```python
def expand_bbox(bbox, image_shape, margin_ratio=0.6, min_size=320):
```

서비스용 crop 영역을 만든다.

동작:

```text
1. bbox 중심점 계산
2. bbox 크기에 margin 추가
3. min_size보다 작으면 최소 크기로 확대
4. 이미지 경계 밖으로 나가면 위치 보정
```

담배꽁초처럼 bbox가 작은 객체는 bbox 그대로 자르면 거의 점처럼 보인다. `min_size`는 작은 객체도 주변 맥락과 함께 보이도록 하는 장치다.

### `crop_image`

```python
def crop_image(image, crop_bbox) -> np.ndarray:
```

OpenCV BGR image에서 crop 영역만 복사해서 반환한다.

`copy()`를 사용한다. 원본 image view를 그대로 들고 있으면 이후 처리에서 원본과 crop이 예상치 않게 연결될 수 있기 때문이다.

### `draw_annotated_crop`

```python
def draw_annotated_crop(crop, object_bbox, crop_bbox, label, confidence):
```

검수용 crop에 bbox와 label을 그린다.

중요한 점은 `object_bbox`는 원본 이미지 기준 좌표이고, `crop`은 잘린 이미지 기준 좌표라는 것이다. 따라서 아래처럼 좌표계를 변환한다.

```text
relative_x1 = object_bbox.x1 - crop_bbox.x1
relative_y1 = object_bbox.y1 - crop_bbox.y1
```

이 변환을 하지 않으면 crop 이미지 바깥 위치에 bbox를 그리게 된다.

## 코드 리뷰: `realsense_3d_publisher.py`

5.2C에서는 snapshot recorder가 2D bbox를 알아야 한다. 하지만 기존 `/detected_objects`는 3D 위치 중심 메시지라 원본 RGB 화면의 bbox 좌표가 없다.

그래서 `realsense_3d_publisher.py`가 YOLO 결과에서 2D bbox metadata를 JSON으로 발행한다.

topic:

```text
/detected_objects_2d
```

message type:

```text
std_msgs/msg/String
```

payload 예:

```json
{
  "stamp_sec": 1779173556.42,
  "frame_id": "camera_color_optical_frame",
  "image_width": 1280,
  "image_height": 720,
  "performance": {
    "fps": 1.4,
    "frame_ms": 730.0,
    "preprocess_ms": 8.2,
    "inference_ms": 690.5,
    "postprocess_ms": 3.1,
    "detections_total": 1,
    "detections_published": 1
  },
  "detections": [
    {
      "class_name": "plastic_bottle",
      "confidence": 0.92,
      "bbox": {"x1": 575, "y1": 610, "x2": 955, "y2": 796},
      "center_px": {"x": 765, "y": 703},
      "position": {"x": 0.08, "y": 0.03, "z": 0.45},
      "depth_m": 0.45
    }
  ]
}
```

이 topic은 백엔드로 보내는 데이터가 아니다. Jetson 내부에서 snapshot crop을 만들기 위한 보조 metadata다.

## 코드 리뷰: `trash_snapshot_recorder.py`

### `Detection2D`

```python
@dataclass(frozen=True)
class Detection2D:
    class_name: str
    confidence: float
    bbox: BoundingBox2D
    stamp_sec: float
    position: Dict[str, float]
    performance: Dict[str, float]
```

`/detected_objects_2d`에서 받은 bbox 후보 하나를 표현한다.
`performance`는 같은 detection frame의 FPS, frame 처리 시간, 추론 시간을 snapshot metadata와 완료 로그에 전달하기 위한 값이다.

### `_on_detection_2d`

```python
def _on_detection_2d(self, msg: String) -> None:
```

JSON 문자열을 파싱해서 `self.latest_detections_2d`에 저장한다.

현재는 최신 frame의 2D detection 목록만 들고 있는 단순 구조다. `/confirmed_trash`가 들어온 뒤 3-frame burst가 진행되는 동안 최신 detection metadata를 crop에 사용한다.

### `_select_crop_detection`

```python
def _select_crop_detection(self, request) -> Optional[Detection2D]:
```

confirmed trash의 class와 같은 2D detection 후보를 고른다. 같은 class 후보가 여러 개면 confidence가 가장 높은 후보를 선택한다.

현재 비교는 class 중심이다.

```text
BOTTLE_CAP
  -> bottle_cap, cap

CIGARETTE_BUTT
  -> cigarette, cigarette_butt
```

추후 같은 class가 화면에 여러 개 있을 때는 3D 위치나 tracking id까지 함께 비교하는 방식으로 고도화할 수 있다.

### `_finalize_snapshot`

기존에는 full snapshot만 저장했다.

```text
debug_image_path
```

5.2C에서는 2D bbox가 있을 때 아래를 추가 저장한다.

```text
service_crop_path
debug_annotated_crop_path
crop_bbox
object_bbox
detection_performance
crop_image_size
source_image_size
```

완료 로그 예:

```text
snapshot capture 완료: trash_id=trash_20260520_duri_000001 type=PLASTIC_BOTTLE jpeg=57854B path=/tmp/trashbot_snapshots/trash_20260520_duri_000001_1779242767736.jpg service_crop=/tmp/trashbot_snapshots/trash_20260520_duri_000001_1779242767736_service_crop.jpg crop_size=320x320 fps=1.4 frame=730.0ms infer=690.5ms
```

저장되는 파일 예:

```text
trash_20260519_duri_000001_1779173556420.jpg
trash_20260519_duri_000001_1779173556420_service_crop.jpg
trash_20260519_duri_000001_1779173556420_debug_crop_annotated.jpg
```

## Jetson RealSense/YOLO 테스트 절차

이 절차는 Jetson에 연결된 RealSense로 실제 YOLO 탐지부터 `/confirmed_trash`, service crop 저장까지 확인하는 방법이다.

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
ros2 pkg executables trashbot_perception | grep -E 'realsense_3d_publisher|trash_snapshot_recorder'
```

기대 결과:

```text
trashbot_perception realsense_3d_publisher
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

만약 `lsusb`에는 보이는데 `rs-enumerate-devices`에서 안 잡히면 librealsense, udev 권한, 커널 모듈, 기존 프로세스 점유 여부를 확인한다.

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

주의:

```text
No RealSense devices were found!
```

이 로그가 나오면 ROS driver는 실행됐지만 카메라 장치를 잡지 못한 것이다. 이때는 `lsusb`, `rs-enumerate-devices`, 기존 카메라 프로세스 점유 여부를 다시 확인한다.

기존 프로세스 확인:

```bash
ps aux | grep -E 'realsense|rs_launch|camera'
```

장치 노드 오류가 나면 한 번 정리하고 다시 띄운다.

예:

```text
[realsense2_camera_node-1] Error starting device:
map_device_descriptor Cannot open '/dev/video1'
Last Error: No such file or directory
```

이 에러는 RealSense ROS driver가 OS의 video device node를 열지 못했다는 뜻이다. YOLO나 5.2C crop 문제가 아니라 USB/V4L2/RealSense driver 쪽 문제다.

정리 후 재확인:

```bash
pkill -f 'realsense2_camera|rs_launch.py|realsense-viewer|rqt_image_view' || true
pgrep -af 'realsense2_camera|rs_launch.py|realsense-viewer|rqt_image_view' || true

lsusb | grep -Ei 'realsense|intel'
ls -l /dev/video*
rs-enumerate-devices
v4l2-ctl --list-devices
```

다시 실행:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch realsense2_camera rs_launch.py \
  rgb_camera.color_profile:=1280x720x30 \
  depth_module.depth_profile:=848x480x30 \
  align_depth.enable:=true \
  pointcloud.enable:=true
```

확인 기준:

```text
lsusb에도 RealSense가 안 보임
  -> USB 연결, 케이블, 포트, 전원 문제 가능성이 큼

lsusb에는 보이는데 /dev/video*가 없음
  -> kernel/librealsense/udev 권한 또는 장치 재연결 문제 가능성

rs-enumerate-devices가 실패
  -> ROS 문제가 아니라 RealSense 장치 인식 문제

/dev/video*는 있는데 /dev/video1만 없음
  -> 장치 번호가 바뀌었거나 driver 시작 중 장치가 다시 잡힌 상황
```

아래 오류가 반복되면 RealSense driver가 frame buffer 또는 processing queue를 다 쓴 상태다.

```text
Out of frame resources!
rs2_allocate_synthetic_video_frame ... Wrong Api Call Sequence
Exception was thrown during callback: Out of frame resources!
```

주요 원인:

```text
1280x720x30 + align_depth + pointcloud가 Jetson에 부담됨
rqt_image_view, realsense-viewer, AI pipeline이 동시에 카메라/프레임을 많이 소비함
이전 RealSense/GUI 프로세스가 남아 있음
USB 대역폭 또는 케이블 상태가 불안정함
```

5.2C crop 테스트에는 pointcloud가 필수는 아니다. 먼저 관련 프로세스를 정리한다.

```bash
pkill -f 'realsense_3d_publisher|detection_transformer|trash_aggregator|trash_snapshot_recorder|realsense2_camera|rs_launch.py|realsense-viewer|rqt_image_view' || true
pgrep -af 'realsense|rs_launch|rqt_image_view|trash_detector|trash_snapshot|detection_transformer|trash_aggregator' || true
```

그 다음 pointcloud를 끄고 FPS를 낮춰 다시 실행한다.

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch realsense2_camera rs_launch.py \
  rgb_camera.color_profile:=1280x720x15 \
  depth_module.depth_profile:=848x480x15 \
  align_depth.enable:=true \
  pointcloud.enable:=false \
  initial_reset:=true
```

그래도 반복되면 더 가볍게 낮춘다.

```bash
ros2 launch realsense2_camera rs_launch.py \
  rgb_camera.color_profile:=640x480x15 \
  depth_module.depth_profile:=640x480x15 \
  align_depth.enable:=true \
  pointcloud.enable:=false \
  initial_reset:=true
```

확인:

```bash
timeout 5 ros2 topic hz /camera/camera/color/image_raw
timeout 5 ros2 topic hz /camera/camera/aligned_depth_to_color/image_raw
ros2 topic echo /camera/camera/color/camera_info --once
```

`depth/color shape 불일치`가 다시 나오면 RealSense driver와 AI pipeline을 모두 끄고 위 순서대로 다시 시작한다.

### 3. RealSense topic 확인

RealSense가 ROS topic을 내고 있는지 확인한다.

```bash
ros2 topic list | grep -E 'camera|image_raw|points'
```

기대 topic 예시는 아래와 같다.

```text
/camera/camera/color/image_raw
/camera/camera/color/camera_info
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/depth/color/points
```

아무것도 나오지 않으면 RealSense driver나 camera launch가 먼저 떠야 한다.

### 4. RealSense 화면 확인

RealSense가 실제로 무엇을 보고 있는지 확인하는 방법은 세 가지가 있다.

#### ROS topic 화면 보기

RealSense ROS driver가 이미 실행 중이면 `rqt_image_view`로 RGB topic을 본다.

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run rqt_image_view rqt_image_view
```

창이 뜨면 topic dropdown에서 아래를 선택한다.

```text
/camera/camera/color/image_raw
```

depth 정렬이 들어오는지도 보고 싶으면 아래 topic도 선택해본다.

```text
/camera/camera/aligned_depth_to_color/image_raw
```

#### RealSense SDK 화면 보기

ROS를 거치지 않고 카메라 하드웨어 자체를 확인하려면 `realsense-viewer`를 쓴다.

```bash
realsense-viewer
```

주의:

```text
realsense-viewer와 realsense2_camera ROS driver를 동시에 켜면 카메라 장치를 서로 잡으려고 해서 충돌할 수 있다.
SDK 단계 확인은 realsense2_camera를 끈 뒤 진행한다.
```

#### YOLO detector 화면 보기

AI pipeline의 detector가 보는 화면과 bbox를 같이 보고 싶으면 `no_display:=false`로 실행한다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.15 \
  no_display:=false \
  display_scale:=0.5 \
  display_every_n:=1 \
  enable_snapshot:=true \
  snapshot_crop_margin_ratio:=0.6 \
  snapshot_min_crop_size:=320 \
  snapshot_output_image_size:=320
```

기대 창:

```text
Trash Detector | RealSense
```

창에서 `d`를 누르면 depth view를 함께 볼 수 있고, `q`를 누르면 종료한다.

주의:

```text
no_display:=false는 Jetson 로컬 GUI 또는 X forwarding이 가능한 SSH 세션에서만 창이 뜬다.
GUI가 없는 SSH 세션에서는 no_display:=true로 실행하고 topic으로 확인한다.
```

`no_display:=false`인데도 창이 안 뜨면 아래를 먼저 확인한다.

```bash
echo "$DISPLAY"
ros2 topic hz /camera/camera/color/image_raw
ros2 topic hz /camera/camera/aligned_depth_to_color/image_raw
ros2 topic echo /camera/camera/color/camera_info --once
ros2 topic echo /trash_detector/heartbeat --once
```

해석:

```text
DISPLAY가 비어 있음
  -> 현재 터미널은 GUI 창을 띄울 수 없는 세션이다.
     Jetson 로컬 터미널에서 실행하거나 SSH X forwarding을 설정해야 한다.

/camera/camera/color/image_raw가 안 들어옴
  -> RealSense RGB topic이 안 살아 있음

/camera/camera/aligned_depth_to_color/image_raw가 안 들어옴
  -> align_depth.enable:=true로 RealSense driver를 다시 실행해야 함

/camera/camera/color/camera_info가 안 들어옴
  -> detector가 camera intrinsic을 못 받아서 화면 callback이 진행되지 않음

/trash_detector/heartbeat가 안 들어옴
  -> realsense_3d_publisher가 시작되지 않았거나 시작 직후 실패
```

`camera_info`와 `/trash_detector/heartbeat`가 모두 나오는데 창이 안 뜨면 detector node는 살아 있는 상태다. 이때는 detector 로그와 OpenCV GUI를 분리해서 확인한다.

```bash
ros2 topic info /detected_objects_2d -v
ros2 topic info /detected_objects -v
timeout 5 ros2 topic echo /detected_objects_2d
timeout 5 ros2 topic echo /detected_objects
```

publisher count가 0이면 AI pipeline의 detector node가 해당 topic을 열지 못한 것이다. publisher count가 1인데 echo가 비어 있으면 detector는 떠 있지만 유효 detection이 아직 없는 상태다.

AI pipeline을 실행한 터미널에서 아래 로그를 확인한다.

```text
모델:
intrinsics 수신
depth/color shape 불일치
trash_detector 시작 실패
```

OpenCV 창 자체가 뜰 수 있는지도 별도로 확인한다.

```bash
python3 - <<'PY'
import cv2
import numpy as np
img = np.zeros((240, 320, 3), dtype=np.uint8)
cv2.putText(img, "opencv display test", (20, 120), cv2.FONT_HERSHEY_SIMPLEX, 0.7, (0, 255, 0), 2)
cv2.imshow("opencv-test", img)
cv2.waitKey(3000)
cv2.destroyAllWindows()
PY
```

이 테스트 창도 안 뜨면 ROS 문제가 아니라 현재 터미널의 X forwarding/OpenCV GUI 문제다. Jetson에 직접 연결된 모니터의 로컬 터미널에서 다시 실행하거나, 화면 확인은 `rqt_image_view`/`realsense-viewer` 쪽으로 진행한다.

OpenCV 창이 뜬 뒤 Ubuntu가 아래처럼 표시할 수 있다.

```text
"Python3" is not responding.
```

이 메시지가 떠도 detector가 바로 죽었다는 뜻은 아니다. TensorRT inference가 느리거나 Jetson 부하가 높으면 OpenCV 창 이벤트 처리가 늦어져 desktop shell이 응답 없음으로 판단할 수 있다.

판단 기준:

```text
창에 bbox/FPS가 한 번이라도 보임
  -> detector inference와 display 경로는 동작한 것

/detected_objects_2d가 계속 나옴
  -> detection publish는 살아 있음

/trash_detector/heartbeat가 나옴
  -> detector node는 살아 있음
```

확인:

```bash
timeout 5 ros2 topic echo /trash_detector/heartbeat
timeout 10 ros2 topic echo /detected_objects_2d
```

5.2C snapshot/crop 검증은 화면 창이 필수는 아니다. 화면 확인이 끝났으면 안정성을 위해 `no_display:=true`로 다시 실행한다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.01 \
  no_display:=true \
  enable_snapshot:=true
```

GUI로 계속 보고 싶으면 무리해서 창을 여러 개 띄우지 않는다. `rqt_image_view`, `realsense-viewer`, detector OpenCV 창을 동시에 켜면 RealSense frame resource 문제가 다시 날 수 있다.

`realsense_3d_publisher`는 color image만으로 바로 화면을 띄우지 않는다. 코드상 아래 세 가지가 먼저 들어와야 detector callback이 진행된다.

```text
color image
aligned depth image
camera_info
```

따라서 RealSense RGB 화면만 빠르게 확인하고 싶으면 `rqt_image_view` 또는 `realsense-viewer`를 먼저 사용한다.

### 5. Nav2 없이 카메라 단독으로 테스트하는 경우

5.2C crop 자체는 Nav2 주행이 없어도 테스트할 수 있다. 다만 `ai_pipeline.launch.py` 안의 `detection_transformer`와 `trash_aggregator`가 `/confirmed_trash`를 만들려면 `/detected_objects`를 `map` frame으로 변환할 수 있어야 한다.

Nav2, SLAM, localization이 실행 중이 아니면 `map` frame이 없을 수 있다. 이때 `detection_transformer`는 아래처럼 실패한다.

```text
TF lookup 실패: camera_color_optical_frame → map
"map" passed to lookupTransform argument target_frame does not exist.
```

카메라 단독 crop 테스트에서는 임시로 아래처럼 둔다.

```text
map == camera_color_optical_frame
```

즉 카메라 좌표계를 map처럼 사용하는 테스트용 static TF를 띄운다.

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
이 상태의 /detected_objects_map 위치는 실제 로봇 map 위치가 아니다.
service_crop/debug_crop_annotated 이미지 생성 확인에는 충분하지만, navigation 좌표 검증이나 백엔드 좌표 저장 검증에는 쓰지 않는다.
실제 로봇에서는 map -> odom -> base_link -> camera_link -> camera_color_optical_frame 흐름이 필요하다.
```

Nav2 없이 테스트할 때 전체 실행 순서:

```text
1. RealSense driver 실행
2. 임시 static TF 실행
3. AI pipeline 실행
4. /detected_objects_2d 확인
5. /detected_objects_map 확인
6. /confirmed_trash 확인
7. /trash_snapshots 확인
8. service/debug crop jpg 확인
```

### 6. Snapshot 저장 경로 정책

기본 저장 경로는 아래다.

```text
/tmp/trashbot_snapshots
```

`/tmp`를 기본값으로 둔 이유는 snapshot JPEG가 최종 보관용 파일이 아니라 debug용 임시 산출물이기 때문이다.

5.2C에서 로컬에 저장되는 debug 산출물:

```text
full snapshot JPEG
service crop JPEG
debug annotated crop JPEG
```

실제 목표 흐름:

```text
snapshot capture
  -> JPEG bytes 생성
  -> service crop 생성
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

테스트 중 선택 경로:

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

### 7. 서비스 이미지 품질 튜닝

서비스에 보여줄 이미지는 아래 파일이다.

```text
*_service_crop.jpg
```

`*_debug_crop_annotated.jpg`는 검수용이라 bbox/class/confidence가 표시된다. 사용자에게 보여주면 안 된다.

서비스 이미지 품질에 영향을 주는 값:

| 항목 | 기본값 | 품질 영향 |
|---|---:|---|
| RealSense color profile | 테스트 중 `640x480x15` 또는 `1280x720x30` | 원본 RGB 해상도. 가장 중요 |
| `snapshot_min_crop_size` | `320` | 작은 bbox crop의 최소 크기 |
| `snapshot_crop_margin_ratio` | `0.6` | bbox 주변 여백 |
| `snapshot_output_image_size` | `320` | 저장되는 최종 service/debug crop 크기 |
| `snapshot_jpeg_quality` | `85` | JPEG 압축 품질 |

5.2C crop은 두 단계를 거친다.

```text
1. bbox 주변을 snapshot_min_crop_size와 snapshot_crop_margin_ratio로 crop
2. service/debug 이미지를 snapshot_output_image_size 정사각형으로 저장
```

직사각형 crop이 생기면 왜곡해서 늘리지 않고, 가장자리 픽셀로 padding한 뒤 정사각형으로 resize한다. 그래서 서비스 UI에서는 항상 같은 크기의 이미지를 받을 수 있다.

서비스용으로는 먼저 아래 조합을 권장한다.

```text
RealSense:
  1280x720x15
  pointcloud=false

Snapshot:
  snapshot_min_crop_size:=320
  snapshot_output_image_size:=320
  snapshot_crop_margin_ratio:=0.8
  snapshot_jpeg_quality:=95
```

RealSense driver:

```bash
ros2 launch realsense2_camera rs_launch.py \
  rgb_camera.color_profile:=1280x720x15 \
  depth_module.depth_profile:=848x480x15 \
  align_depth.enable:=true \
  pointcloud.enable:=false \
  initial_reset:=true
```

AI pipeline:

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.05 \
  no_display:=true \
  enable_snapshot:=true \
  snapshot_crop_margin_ratio:=0.8 \
  snapshot_min_crop_size:=320 \
  snapshot_output_image_size:=320 \
  snapshot_jpeg_quality:=95
```

작은 crop을 억지로 키우지 않으려면 `snapshot_min_crop_size:=320`, `snapshot_output_image_size:=320` 조합을 쓴다. 더 크게 보여야 하는 서비스 화면이 필요할 때만 `snapshot_output_image_size`를 640 이상으로 올린다. 단, output size만 키우면 원본 디테일이 새로 생기는 것은 아니므로 원본 color profile을 `1280x720`으로 올리는 것이 먼저다.

권장 판단:

```text
안정성 우선:
  RealSense 640x480x15
  snapshot_min_crop_size:=320
  snapshot_output_image_size:=320
  snapshot_jpeg_quality:=95

서비스 화질 우선:
  RealSense 1280x720x15
  snapshot_min_crop_size:=320
  snapshot_output_image_size:=320
  snapshot_jpeg_quality:=95
```

주의:

```text
1280x720x30 + align_depth + pointcloud=true는 Jetson에서 Out of frame resources가 날 수 있다.
서비스 crop은 bbox가 없는 *_service_crop.jpg를 사용한다.
debug_crop_annotated는 운영자/학습데이터 검수용이다.
```

### 8. AI pipeline 실행

아래 실행은 RealSense driver가 떠 있고, Nav2/SLAM 또는 위의 임시 static TF로 `map -> camera_color_optical_frame` 변환이 가능한 상태를 가정한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws

source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.15 \
  no_display:=false \
  enable_snapshot:=true \
  snapshot_crop_margin_ratio:=0.6 \
  snapshot_min_crop_size:=320 \
  snapshot_output_image_size:=320
```

위처럼 `snapshot_dir`를 생략하면 기본값인 `/tmp/trashbot_snapshots`에 저장된다.

VS Code SSH에서 바로 보고 싶으면 아래처럼 `snapshot_dir`를 명시한다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.15 \
  no_display:=false \
  enable_snapshot:=true \
  snapshot_dir:=/home/jetson/S14P31C205/debug_snapshots \
  snapshot_crop_margin_ratio:=0.6 \
  snapshot_min_crop_size:=320 \
  snapshot_output_image_size:=320
```

## 확인 방법

### topic 확인

```bash
ros2 topic list | grep -E 'detected_objects|detected_objects_2d|confirmed|trash_snapshots|camera'
```

기대 topic:

```text
/detected_objects
/detected_objects_map
/detected_objects_2d
/confirmed_trash
/trash_snapshots
```

### 2D bbox metadata 확인

```bash
ros2 topic echo /detected_objects_2d
```

기대 출력 일부:

```text
data: '{"stamp_sec": ..., "detections": [{"class_name": "plastic_bottle", "confidence": 0.92, "bbox": {"x1": ..., "y1": ..., "x2": ..., "y2": ...}}]}'
```

`/detected_objects_2d`가 아무것도 안 나오면 아래 순서로 확인한다.

```bash
ros2 topic hz /camera/camera/color/image_raw
ros2 topic hz /camera/camera/aligned_depth_to_color/image_raw
ros2 topic echo /camera/camera/color/camera_info --once
ros2 topic echo /trash_detector/heartbeat --once
ros2 topic echo /detected_objects
```

해석:

```text
/camera/... image topic이 안 나옴
  -> RealSense ROS driver 문제

/trash_detector/heartbeat가 안 나옴
  -> realsense_3d_publisher가 실행되지 않았거나 시작 중 실패

/trash_detector/heartbeat는 나오는데 /detected_objects가 안 나옴
  -> YOLO detection이 0건이거나 depth가 유효 범위 밖이라 미발행

/detected_objects는 나오는데 /detected_objects_2d가 안 나옴
  -> detector node 로그와 detection_2d_topic 설정 확인
```

`realsense_3d_publisher`는 아래 조건을 만족할 때 `/detected_objects_2d`를 발행한다.

```text
YOLO bbox가 있음
aligned depth가 color와 같은 크기로 들어옴
bbox 중심부 depth가 유효함
depth가 min_depth/max_depth 범위 안에 있음
```

처음 테스트할 때는 물체를 너무 가깝게 두지 않는다. 기본 depth 범위는 `0.3m ~ 3.0m`이므로 페트병이나 병뚜껑을 카메라에서 0.5m 정도 앞에 두고 시작한다.

탐지가 약하면 confidence를 더 낮춰서 확인한다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.05 \
  no_display:=false \
  display_scale:=0.5 \
  display_every_n:=1 \
  enable_snapshot:=true \
  snapshot_crop_margin_ratio:=0.6 \
  snapshot_min_crop_size:=320 \
  snapshot_output_image_size:=320
```

### map detection 확인

```bash
ros2 topic echo /detected_objects_map
```

기대 출력 일부:

```yaml
header:
  frame_id: map
detections:
- results:
  - hypothesis:
      class_id: plastic_bottle
      score: 0.92
```

Nav2 없이 임시 static TF를 사용한 경우에도 `frame_id: map`으로 나온다. 이때 위치 값은 crop 테스트용 임시 좌표로만 본다.

### snapshot metadata 확인

```bash
ros2 topic echo /trash_snapshots
```

기대 출력 일부:

```text
service_crop_path
debug_annotated_crop_path
crop_bbox
object_bbox
crop_image_size
source_image_size
```

### 저장 파일 확인

터미널 6:

```bash
watch -n 1 'ls -lh /tmp/trashbot_snapshots'
```

기대 파일:

```text
*.jpg
*_service_crop.jpg
*_debug_crop_annotated.jpg
```

프로젝트 내부 경로를 사용했다면:

```bash
watch -n 1 'ls -lh /home/jetson/S14P31C205/debug_snapshots'
```

파일 타입 확인:

```bash
file /tmp/trashbot_snapshots/*.jpg
```

기대 결과:

```text
/tmp/trashbot_snapshots/trash_20260519_duri_000001_1779173556420.jpg: JPEG image data
/tmp/trashbot_snapshots/trash_20260519_duri_000001_1779173556420_service_crop.jpg: JPEG image data
/tmp/trashbot_snapshots/trash_20260519_duri_000001_1779173556420_debug_crop_annotated.jpg: JPEG image data
```

Ubuntu GUI가 가능한 Jetson 로컬 터미널이면 파일 관리자에서 `/tmp` 폴더를 바로 열 수 있다.

```bash
xdg-open /tmp/trashbot_snapshots
```

`xdg-open`이 안 되면 아래처럼 직접 파일 관리자를 실행한다.

```bash
nautilus /tmp/trashbot_snapshots
```

VS Code SSH에서 보고 싶으면 `/home/jetson/S14P31C205/debug_snapshots` 경로를 사용하고 프로젝트 탐색기에서 해당 폴더를 열어 확인한다.

## 성공 기준

- `/detected_objects_2d`에 YOLO 2D bbox JSON이 나온다.
- `/confirmed_trash` 발생 후 `/trash_snapshots` metadata가 나온다.
- metadata에 `service_crop_path`가 포함된다.
- metadata에 `debug_annotated_crop_path`가 포함된다.
- 서비스 crop은 bbox 표시가 없는 쓰레기 중심 이미지다.
- debug annotated crop은 bbox/class/confidence가 표시된다.

## 한계와 다음 단계

현재 5.2C는 최신 2D detection 중 class가 같은 후보를 사용한다. 같은 class 쓰레기가 화면에 여러 개 있으면 confidence가 높은 후보가 선택될 수 있다.

다음 단계에서 개선할 수 있는 항목:

- `/detected_objects_2d`와 `/confirmed_trash` timestamp 차이 제한
- 2D bbox 중심성과 frame 중심성 점수화
- 같은 class 다중 객체를 3D 위치로 매칭
- blur score 기반 best frame 선택
- S3 업로드 시 `service_crop`을 기본 이미지로 사용
