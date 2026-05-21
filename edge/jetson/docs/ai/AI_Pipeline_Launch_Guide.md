# AI Pipeline Launch Guide

날짜: 2026-05-17  
범위: Jetson RealSense/YOLO perception pipeline  
대상 파일: `edge/jetson/ros2_ws/src/trashbot_perception/launch/ai_pipeline.launch.py`

## 목적

`ai_pipeline.launch.py`는 실제 로봇에서 쓰레기를 탐지하고, 탐지 좌표를 map 좌표로 변환한 뒤, 확정된 쓰레기를 `/confirmed_trash`로 내보내는 perception pipeline의 기본 실행 파일이다.

이 파일 하나가 자율주행, 탐지, 서버 연동을 직접 모두 실행하는 것은 아니다. 대신 서버 연동 직전까지의 AI perception 흐름을 묶는다.

```text
RealSense ROS2 camera topics
  -> realsense_3d_publisher
  -> /detected_objects
  -> detection_transformer
  -> /detected_objects_map
  -> trash_aggregator
  -> /confirmed_trash
```

서버로 보내려면 MQTT bridge를 별도 터미널에서 함께 실행한다.

```text
/confirmed_trash
  -> trash_event_bridge
  -> MQTT trash_detected
  -> Backend
```

## 왜 필요한가

이전에는 `realsense_3d_publisher.py`를 직접 실행하면서 모델 경로, 입력 크기, confidence, display 여부를 매번 손으로 넣어야 했다.

실제 로봇 테스트에서는 아래 값들이 반복해서 필요하다.

| 항목 | 이유 |
|---|---|
| `model` | Jetson에서 빌드한 TensorRT FP16 engine을 사용해야 실제 성능을 볼 수 있음 |
| `imgsz=1024` | 담배꽁초처럼 작은 객체는 640 이하에서 탐지가 크게 약해짐 |
| `conf=0.15` | 작은 객체 recall을 확보하기 위한 낮은 confidence 기준 |
| display on/off | 디버깅 때는 화면이 필요하지만, 자율주행 중에는 GUI가 FPS를 크게 낮출 수 있음 |
| camera topic | 나중에 VSLAM용 resize stream과 detection용 high-res stream을 나누기 위함 |

그래서 `ai_pipeline.launch.py`에서 주요 설정을 launch argument로 열어둔다.

## 실행 전 준비

### 1. ROS2 workspace source

노트북에서 실행할 때:

```bash
source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
```

Jetson에서 실행할 때:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
```

빌드가 안 되어 있으면 먼저 빌드한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
colcon build --symlink-install --packages-select trashbot_perception trashbot_mqtt_bridge
source install/setup.bash
```

노트북 경로에서는 `/home/jetson/S14P31C205` 대신 `/home/ssafy/turtle/S14P31C205`를 사용한다.

### 2. RealSense camera topic 실행

`ai_pipeline.launch.py`는 RealSense driver를 직접 실행하지 않는다. 먼저 `realsense2_camera`가 color/depth/camera_info topic을 publish하고 있어야 한다.

기본 확인용:

```bash
ros2 launch realsense2_camera rs_launch.py \
  align_depth.enable:=true
```

탐지용 고해상도 RGB를 쓰고 싶을 때는 팀 설정에 맞춰 color profile을 올린다.

```bash
ros2 launch realsense2_camera rs_launch.py \
  align_depth.enable:=true \
  rgb_camera.color_profile:=1280x720x30 \
  depth_module.depth_profile:=848x480x30
```

RGB와 depth 해상도가 다른 이유:

```text
RGB camera:
  사람이 보는 컬러 이미지
  YOLO가 작은 객체를 찾는 주 입력
  담배꽁초/병뚜껑 때문에 1280x720처럼 높은 해상도가 유리함

Depth module:
  거리 측정용 적외선 depth 이미지
  D435i에서 848x480x30이 흔히 쓰이는 안정적인 depth profile
  1280x720 depth보다 부하가 낮고 VSLAM/거리 계산에 충분한 경우가 많음
```

RealSense는 RGB 센서와 depth 센서가 별도라서 두 stream의 native profile을 다르게 잡을 수 있다. `align_depth.enable:=true`를 켜면 driver가 depth를 color 기준으로 맞춘 aligned depth topic을 만들어준다.

즉 이 설정의 의도는 다음과 같다.

```text
RGB:
  탐지 성능을 위해 high-res 유지

Depth:
  거리 계산과 VSLAM 부담을 고려해 848x480 사용

aligned_depth_to_color:
  YOLO bbox 중심 픽셀에서 depth를 읽을 수 있도록 color frame 기준으로 정렬
```

필수 topic 확인:

```bash
ros2 topic list | grep -E 'camera|color|depth|points'
```

최소한 아래 topic이 있어야 한다.

```text
/camera/camera/color/image_raw
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/color/camera_info
```

## 기본 실행

### 터미널 1: RealSense camera

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch realsense2_camera rs_launch.py \
  align_depth.enable:=true \
  rgb_camera.color_profile:=1280x720x30 \
  depth_module.depth_profile:=848x480x30
```

### 터미널 2: AI perception pipeline

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch trashbot_perception ai_pipeline.launch.py
```

기본값은 Jetson의 1024 FP16 engine을 사용한다.

```text
model=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine
imgsz=1024
conf=0.15
no_display=false
display_every_n=5
```

즉 화면은 기본으로 켜져 있지만, 매 프레임 그리지 않고 5프레임마다 한 번 갱신한다. 추론과 ROS2 publish는 매 프레임 수행한다.

### 터미널 3: MQTT trash event bridge

실제 서버로 `trash_detected`를 보내려면 MQTT 환경변수를 먼저 설정하고 `trash_event_bridge`를 실행한다.

```bash
export MQTT_HOST=echoturtle.kr
export MQTT_PORT=8883
export MQTT_USE_TLS=true
export MQTT_USERNAME=iot-server
export IOT_MQTT_PASSWORD='BE_or_Infra_에서_받은_비밀번호'

export ROBOT_ID=turtle_small_001
export ROBOT_NAME="작은 거북이"
export PLOGGING_ID=plogging_test_001

source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge trash_event_bridge
```

## 주요 launch argument

| argument | 기본값 | 설명 |
|---|---|---|
| `model` | `/home/jetson/.../d2_yolo26s_1024_fp16.engine` | YOLO/TensorRT 모델 경로 |
| `imgsz` | `1024` | YOLO 입력 크기. TensorRT engine 빌드 크기와 맞아야 함 |
| `conf` | `0.15` | confidence threshold |
| `agnostic_nms` | `true` | 같은 위치의 중복 class 후보를 confidence가 높은 bbox 위주로 정리 |
| `device` | `cuda` | PyTorch 모델일 때 사용할 장치. TensorRT engine은 `.to(device)`를 사용하지 않음 |
| `no_display` | `false` | `true`면 OpenCV 화면을 끔 |
| `display_scale` | `0.5` | 화면 표시 크기 축소 비율 |
| `display_every_n` | `5` | 화면을 N프레임마다 한 번만 갱신 |
| `min_depth` | `0.3` | 유효 depth 최소값 |
| `max_depth` | `3.0` | 유효 depth 최대값 |
| `color_topic` | `/camera/camera/color/image_raw` | 탐지에 사용할 RGB image topic |
| `depth_topic` | `/camera/camera/aligned_depth_to_color/image_raw` | RGB에 align된 depth topic |
| `camera_info_topic` | `/camera/camera/color/camera_info` | RGB camera intrinsics topic |

## 실행 예시

### 화면 보면서 디버깅

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  no_display:=false \
  display_every_n:=5
```

화면이 너무 느리면 `display_every_n`을 키운다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  no_display:=false \
  display_every_n:=10
```

### 실제 자율주행 중 운영

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  no_display:=true
```

자율주행 중에는 GUI 표시가 전체 FPS를 누를 수 있으므로 `no_display:=true`가 더 적합하다.

### 모델 경로 직접 지정

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.15
```

### 노트북에서 다른 모델로 확인

노트북에는 Jetson 기본 engine 경로가 없을 수 있다. 이때는 `model`을 노트북 경로로 직접 넘긴다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/ssafy/turtle/S14P31C205/ai/models/trained/best.pt \
  imgsz:=1024 \
  conf:=0.15
```

## 화면 FPS와 추론 속도

OpenCV 화면을 켜면 실제 추론보다 화면 처리에서 병목이 생길 수 있다.

화면 표시 때 추가되는 일:

```text
YOLO bbox 그리기
3D 좌표 label 그리기
depth colormap 생성
display resize
cv2.imshow
X11/GUI 렌더링
```

그래서 로그상 추론/프레임 처리 시간이 50~60ms로 보여도, 화면이 1~2 FPS처럼 느리게 움직일 수 있다. 이때는 탐지 자체가 느린 것과 화면 렌더링이 느린 것을 구분해야 한다.

권장:

| 상황 | 설정 |
|---|---|
| 사람이 화면으로 확인 | `no_display:=false display_every_n:=5` |
| 화면이 너무 끊김 | `display_every_n:=10` |
| 실제 자율주행 | `no_display:=true` |
| FPS 벤치마크 | `no_display:=true --ros-args --log-level trash_detector:=debug` |

## VSLAM과 함께 사용할 때

상세 설계는 [VSLAM Detection Stream Split Guide](VSLAM_Detection_Stream_Split_Guide.md)를 본다.

요약하면, 담배꽁초나 병뚜껑은 픽셀 크기가 작아서 탐지 쪽은 높은 RGB 해상도와 `imgsz=1024`가 유리하다. 반면 VSLAM/RTAB-Map은 높은 해상도를 그대로 쓰면 CPU와 메모리 부담이 커질 수 있어 480 계열 입력을 선호한다.

따라서 목표 구조는 다음과 같다.

```text
RealSense 원본 RGB-D
  -> VSLAM용 resize stream       예: 640x480 또는 848x480
  -> Detection용 high-res stream 예: 1280x720 RGB -> YOLO imgsz 1024
```

중요한 점:

```text
YOLO imgsz=1024는 모델 입력 크기다.
카메라 원본 해상도와 같은 뜻은 아니다.
```

원본 RGB가 640x480이면 YOLO가 1024로 resize하더라도 이미 사라진 작은 객체 디테일은 복구되지 않는다. 그래서 탐지용 원본 RGB는 가능한 한 1280 계열을 유지하는 편이 좋다.

## topic 분리 준비

현재 `realsense_3d_publisher.py`는 아래 topic argument를 받는다.

```text
--color-topic
--depth-topic
--camera-info-topic
```

나중에 resize node가 들어오면 launch에서 topic만 바꾸면 된다.

예:

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  color_topic:=/camera/detection/color/image_raw \
  depth_topic:=/camera/detection/aligned_depth_to_color/image_raw \
  camera_info_topic:=/camera/detection/color/camera_info
```

VSLAM 쪽은 별도 launch에서 resize된 topic을 구독하게 한다.

```text
/camera/vslam/color/image_raw
/camera/vslam/aligned_depth_to_color/image_raw
/camera/vslam/color/camera_info
```

## 성공 확인

AI pipeline이 정상 동작하면 아래 topic이 보여야 한다.

```bash
ros2 topic list | grep -E 'detected|confirmed|marker|trash'
```

기대 topic:

```text
/detected_objects
/detected_objects_map
/detection_markers
/confirmed_trash
/trash_detector/heartbeat
```

`/confirmed_trash` 확인:

```bash
ros2 topic echo /confirmed_trash
```

`trash_event_bridge`까지 켜져 있으면 확정 쓰레기마다 MQTT publish 로그가 나온다.

```text
trash_detected publish: message_id=msg_... trash_id=trash_... type=BOTTLE_CAP conf=0.850 mid=1
```

이 로그는 Jetson MQTT client가 broker로 publish를 수행했다는 뜻이다. BE가 실제로 수신했는지는 BE/Infra 로그에서 `message_id` 기준으로 최종 확인한다.

## 주의 사항

### `ai_pipeline.launch.py`는 카메라 driver를 켜지 않는다

RealSense topic이 없으면 `realsense_3d_publisher`는 color/depth/camera_info를 받지 못한다. 따라서 먼저 `realsense2_camera`를 실행해야 한다.

### TensorRT engine과 imgsz는 맞춰야 한다

1024로 export한 engine은 실행도 `imgsz:=1024`로 맞춘다. 640 engine을 1024로 실행하거나 반대로 실행하면 성능/동작이 예상과 달라질 수 있다.

### 서버 연동은 `trash_event_bridge`가 담당한다

`ai_pipeline.launch.py`는 `/confirmed_trash`까지만 만든다. MQTT `trash_detected` 전송은 `trash_event_bridge`가 담당한다.

### VSLAM과 Detection은 같은 RealSense를 공유한다

같은 D435i를 두 개의 driver가 동시에 잡는 구조는 피한다. 한 driver가 원본을 publish하고, 필요한 해상도별 stream은 resize/relay node로 나누는 방향이 좋다.
