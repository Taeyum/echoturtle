# VSLAM Detection Stream Split Guide

날짜: 2026-05-17  
범위: RealSense D435i, VSLAM/RTAB-Map, YOLO detection stream 분리 설계  
관련 파일:

- `edge/jetson/ros2_ws/src/trashbot_perception/launch/ai_pipeline.launch.py`
- `edge/jetson/ros2_ws/src/trashbot_perception/launch/realsense_stream_splitter.launch.py`
- `edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/realsense_3d_publisher.py`
- `edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/realsense_stream_splitter.py`

## 목적

실제 로봇에서는 RealSense D435i 하나를 VSLAM과 쓰레기 탐지가 함께 사용한다.

문제는 두 작업이 원하는 입력 특성이 다르다는 점이다.

| 작업 | 원하는 입력 | 이유 |
|---|---|---|
| VSLAM/RTAB-Map | 480 계열 RGB-D | CPU/메모리 부담을 줄이고 안정적인 mapping 유지 |
| YOLO detection | 고해상도 RGB + aligned depth | 담배꽁초, 병뚜껑 같은 작은 객체를 놓치지 않기 위함 |

따라서 목표는 카메라를 두 번 켜는 것이 아니라, RealSense driver는 한 번만 실행하고 중간에서 목적별 topic을 나누는 것이다.

## 핵심 결론

최종 구조는 아래가 좋다.

```text
RealSense D435i driver
  -> 원본 RGB-D topics
      -> VSLAM용 resize/relay topics
      -> Detection용 high-res topics
```

같은 D435i를 두 개의 `realsense2_camera` driver가 동시에 잡는 구조는 피한다. USB 대역폭, device lock, timestamp 동기화, TF가 꼬일 수 있다.

## RGB와 depth 해상도가 달라도 되는 이유

RealSense D435i에는 RGB 센서와 depth 센서가 따로 있다.

```text
RGB sensor:
  컬러 이미지 생성
  YOLO 탐지의 주 입력

Depth sensor:
  적외선 기반 거리 이미지 생성
  bbox 중심 픽셀의 3D 좌표 계산과 VSLAM RGB-D 입력에 사용
```

그래서 RGB와 depth는 서로 다른 profile을 사용할 수 있다.

예:

```bash
ros2 launch realsense2_camera rs_launch.py \
  align_depth.enable:=true \
  rgb_camera.color_profile:=1280x720x30 \
  depth_module.depth_profile:=848x480x30
```

이 설정의 의미:

```text
RGB 1280x720x30:
  작은 객체 탐지를 위해 컬러 이미지를 크게 받음

Depth 848x480x30:
  D435i에서 많이 쓰는 안정적인 depth profile
  1280 depth보다 처리 부담이 낮음

align_depth.enable:=true:
  depth를 color 기준으로 정렬한 aligned depth topic을 publish
  YOLO bbox 중심 픽셀에서 depth를 읽기 위해 필요
```

즉 RGB와 depth native 해상도는 다를 수 있지만, 탐지 노드는 color image와 aligned depth image의 픽셀 좌표가 맞아야 한다.

현재 `realsense_3d_publisher.py`는 아래 조건을 검사한다.

```text
depth/color shape 불일치:
  align_depth.enable:=true 확인
```

이 경고가 뜨면 bbox 중심 픽셀과 depth 픽셀이 맞지 않아 3D 좌표가 틀어질 수 있다.

## YOLO imgsz와 카메라 해상도는 다르다

`imgsz=1024`는 YOLO 모델에 넣기 전 내부 resize 크기다. 카메라가 반드시 1024x1024로 publish해야 한다는 뜻은 아니다.

```text
카메라 RGB 원본:
  예: 1280x720

YOLO 입력:
  예: imgsz=1024로 letterbox/resize
```

중요한 점은 원본 RGB가 너무 낮으면 작은 객체 정보가 이미 사라진다는 것이다.

```text
640x480 원본 -> 1024 YOLO:
  이미 작게 찍힌 담배꽁초를 키우는 것
  사라진 디테일은 복구되지 않음

1280x720 원본 -> 1024 YOLO:
  작은 객체가 원본에서 더 많은 픽셀을 차지함
  탐지에 유리
```

그래서 담배꽁초 탐지를 우선하면 detection용 RGB는 1280 계열을 유지하는 편이 좋다.

## 권장 topic 구조

초기 RealSense driver topic:

```text
/camera/camera/color/image_raw
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/color/camera_info
```

현재 `realsense_stream_splitter`가 아래처럼 목적별 topic을 나눈다.

```text
/camera/detection/color/image_raw
/camera/detection/aligned_depth_to_color/image_raw
/camera/detection/color/camera_info

/camera/vslam/color/image_raw
/camera/vslam/aligned_depth_to_color/image_raw
/camera/vslam/color/camera_info
```

Detection stream:

```text
원본 또는 high-res 유지
YOLO imgsz=1024
trash detection / 3D 좌표 계산에 사용
```

VSLAM stream:

```text
640x480 또는 848x480 등으로 resize
RTAB-Map / RGB-D odometry에 사용
```

## 현재 코드에서 구현된 부분

`realsense_stream_splitter.py`는 RealSense 원본 topic을 받아 아래 두 갈래로 publish한다.

```text
입력:
  /camera/camera/color/image_raw
  /camera/camera/aligned_depth_to_color/image_raw
  /camera/camera/color/camera_info

출력 1: detection용 원본 relay
  /camera/detection/color/image_raw
  /camera/detection/aligned_depth_to_color/image_raw
  /camera/detection/color/camera_info

출력 2: VSLAM용 resize stream
  /camera/vslam/color/image_raw
  /camera/vslam/aligned_depth_to_color/image_raw
  /camera/vslam/color/camera_info
```

detection용은 작은 객체 픽셀 정보를 보존하기 위해 원본을 그대로 relay한다. VSLAM용은 기본 `640x480`으로 resize한다.

```bash
ros2 launch trashbot_perception realsense_stream_splitter.launch.py \
  vslam_width:=640 \
  vslam_height:=480
```

`Image` topic은 `qos_profile_sensor_data`로 publish한다. 카메라 프레임은 고주파 stream이라 한 프레임을 놓쳐도 다음 프레임이 곧 오기 때문이다.

`CameraInfo` topic은 reliable QoS로 publish한다. `realsense_3d_publisher`와 RTAB-Map 계열 노드가 camera intrinsic을 안정적으로 받아야 하고, reliable subscriber와 best-effort publisher가 만나면 아래처럼 QoS mismatch가 날 수 있기 때문이다.

```text
New publisher discovered on topic '/camera/detection/color/camera_info',
offering incompatible QoS. Last incompatible policy: RELIABILITY
```

`CameraInfo`는 단순히 width/height만 바꾸면 안 된다. resize 비율에 맞춰 `K`, `P` 행렬의 focal length와 principal point도 함께 보정해야 한다.

```text
fx, cx: x scale 적용
fy, cy: y scale 적용
```

현재 splitter는 VSLAM용 camera_info를 publish할 때 이 값을 같이 보정한다.

## detection 노드에서 준비된 부분

`realsense_3d_publisher.py`는 detection 입력 topic을 인자로 받을 수 있다.

```bash
ros2 run trashbot_perception realsense_3d_publisher \
  --color-topic /camera/detection/color/image_raw \
  --depth-topic /camera/detection/aligned_depth_to_color/image_raw \
  --camera-info-topic /camera/detection/color/camera_info
```

`ai_pipeline.launch.py`에서도 같은 값을 launch argument로 넘길 수 있다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  color_topic:=/camera/detection/color/image_raw \
  depth_topic:=/camera/detection/aligned_depth_to_color/image_raw \
  camera_info_topic:=/camera/detection/color/camera_info
```

즉 detection 코드는 크게 바꾸지 않고 topic 연결만 detection 전용 topic으로 바꾸면 된다.

## 전체 연동 때의 실행 흐름

최종적으로는 아래 순서가 자연스럽다.

```text
1. RealSense driver 실행
   원본 RGB-D publish

2. stream split/resize node 실행
   detection용 topic과 VSLAM용 topic 생성

3. VSLAM/RTAB-Map 실행
   resize된 480 계열 topic 구독
   map/odom/TF 생성

4. AI pipeline 실행
   detection용 high-res topic 구독
   /detected_objects 발행

5. detection_transformer
   camera frame 탐지 좌표를 map frame으로 변환

6. trash_aggregator
   같은 쓰레기가 여러 번 관측되면 /confirmed_trash 발행

7. trash_event_bridge
   /confirmed_trash를 MQTT trash_detected로 서버 전송
```

그림으로 보면:

```text
RealSense
  -> split/resize
      -> VSLAM topics
          -> RTAB-Map
          -> map / odom / TF

      -> Detection topics
          -> realsense_3d_publisher
          -> /detected_objects
          -> detection_transformer
          -> /detected_objects_map
          -> trash_aggregator
          -> /confirmed_trash
          -> trash_event_bridge
          -> MQTT
```

## 테스트 체크리스트

### RealSense 원본 확인

```bash
ros2 topic list | grep -E 'camera|color|depth'
```

### Detection stream 확인

```bash
ros2 topic hz /camera/detection/color/image_raw
ros2 topic hz /camera/detection/aligned_depth_to_color/image_raw
```

### VSLAM stream 확인

```bash
ros2 topic hz /camera/vslam/color/image_raw
ros2 topic hz /camera/vslam/aligned_depth_to_color/image_raw
```

### AI pipeline topic 확인

```bash
ros2 topic list | grep -E 'detected|confirmed|trash'
```

기대 topic:

```text
/detected_objects
/detected_objects_map
/confirmed_trash
/trash_detector/heartbeat
```

### MQTT publish 확인

```text
trash_detected publish: message_id=msg_... trash_id=trash_... type=... conf=... mid=...
```

이 로그가 나오면 Jetson이 broker로 publish를 수행한 것이다. 서버 최종 수신 여부는 BE/Infra 로그에서 `message_id` 기준으로 확인한다.

## 앞으로 정해야 할 것

| 항목 | 결정 필요 |
|---|---|
| RealSense 원본 RGB profile | `1280x720x30` 유지 여부 |
| RealSense depth profile | `848x480x30` 또는 다른 profile |
| resize node 담당 패키지 | perception / localization / 별도 camera pipeline |
| detection topic 이름 | `/camera/detection/...` 형태로 통일할지 |
| VSLAM topic 이름 | `/camera/vslam/...` 형태로 통일할지 |
| aligned depth 생성 위치 | RealSense driver에서 1회 생성할지, split 이후 재정렬할지 |
| 실제 자율주행 시 display | 기본 `no_display:=true`로 운영할지 |
