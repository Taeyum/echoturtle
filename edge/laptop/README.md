# Jetson RealSense 토픽을 노트북에서 확인하기

목표는 단순하다.

- Jetson: RealSense D435i의 RGB-D 카메라 토픽만 publish
- 노트북: Jetson에서 올라온 `/camera/camera/*` 토픽만 수신 확인
- 이번 단계에서는 RTAB-Map, 외부 IMU, D435i IMU 토픽을 필수로 보지 않는다.

## 전제조건

- Jetson과 노트북이 같은 네트워크에 있어야 한다.
- 이 repo의 기본값은 `ROS_DOMAIN_ID=0`, `ROS_LOCALHOST_ONLY=0`이다.
- 학교 Wi-Fi처럼 multicast/discovery를 막는 네트워크에서는 실패할 수 있다. 이때는 핫스팟이나 유선 LAN으로 먼저 검증한다.

## 1. Jetson에서 RealSense만 실행

Jetson 터미널에서:

```bash
bash ~/S14P31C205/edge/jetson/scripts/run_realsense_color_depth_in_docker.sh light
```

이 터미널은 계속 켜둔다.

## 2. Jetson에서 토픽 확인

Jetson 새 터미널에서:

```bash
bash ~/S14P31C205/edge/jetson/scripts/check_d435i_topics.sh
```

필수 토픽은 아래만 본다.

```text
/camera/camera/color/image_raw
/camera/camera/color/camera_info
/camera/camera/depth/image_rect_raw
/camera/camera/depth/camera_info
/camera/camera/aligned_depth_to_color/image_raw
```

## 3. 노트북에서 Jetson 토픽 수신 확인

노트북 터미널에서:

```bash
bash ~/S14P31C205/edge/laptop/scripts/check_camera_topics.sh
```

노트북 확인 스크립트는 RTAB-Map 입력에 필요한 토픽만 필수로 본다.

```text
/camera/camera/color/image_raw
/camera/camera/color/camera_info
/camera/camera/aligned_depth_to_color/image_raw
```

데이터가 실제로 흐르는지도 보려면:

```bash
CHECK_HZ=true bash ~/S14P31C205/edge/laptop/scripts/check_camera_topics.sh
```

## 안 보일 때

Jetson에서는 보이는데 노트북에서 `MISS`가 뜨면 카메라 문제가 아니라 ROS 2 네트워크 discovery 문제일 가능성이 크다.

확인:

```bash
ros2 topic list | grep '^/camera/camera'
```

그래도 안 보이면 Jetson과 노트북을 같은 휴대폰 핫스팟 또는 유선 LAN에 붙여서 다시 확인한다.
