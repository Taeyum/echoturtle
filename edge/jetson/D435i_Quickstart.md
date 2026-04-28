# D435i Quickstart

## 결론

- Jetson에서 D435i를 확인할 때는 `카메라 실행 -> 토픽 확인 -> 수신 주기 확인` 순서로 보면 된다.
- 먼저 `color/depth`가 정상적으로 publish되는지 확인하고, 필요하면 IMU를 켠다.
- 오늘 기준으로는 `scripts/run_d435i_rgbd_camera.sh`와 `scripts/check_d435i_topics.sh`만 있어도 1차 검증이 가능하다.

## 1. 카메라 실행

```bash
bash edge/jetson/scripts/run_d435i_rgbd_camera.sh 640x480x15 640x480x15 false
```

- 첫 번째 인자: `color_profile`
- 두 번째 인자: `depth_profile`
- 세 번째 인자: `IMU 사용 여부`

IMU까지 같이 켜고 싶으면:

```bash
bash edge/jetson/scripts/run_d435i_rgbd_camera.sh 640x480x15 640x480x15 true
```

## 2. 토픽 확인

```bash
bash edge/jetson/scripts/check_d435i_topics.sh
```

이 스크립트는 아래를 한 번에 확인한다.

- `/camera` 관련 토픽 목록
- `color`, `depth`, `gyro`, `accel`, `imu` 존재 여부

## 3. 토픽 수신 주기 확인

예시:

```bash
python3 edge/jetson/scripts/ros2_raw_rate_probe.py --ros-args -p topic:=/camera/camera/color/image_raw -p duration_sec:=5.0 -p msg_kind:=image
python3 edge/jetson/scripts/ros2_raw_rate_probe.py --ros-args -p topic:=/camera/camera/depth/image_rect_raw -p duration_sec:=5.0 -p msg_kind:=image
```

## 4. 저대역폭 depth-only 확인

연속성이 나쁘면 depth-only 저해상도 모드로 먼저 확인한다.

```bash
bash edge/jetson/scripts/run_d435i_depth_low_bandwidth.sh 424x240x15
```

## 5. 오늘 확인 기준

- D435i 장치가 인식되는가
- `realsense2_camera`가 실행되는가
- `/camera/camera/color/image_raw`
- `/camera/camera/depth/image_rect_raw`
- IMU를 켰다면 `gyro`, `accel`, `imu` 관련 토픽이 보이는가
- 토픽 주기가 크게 흔들리지 않는가

## 6. 주의할 점

- `realsense-viewer`와 ROS 드라이버를 동시에 켜지 않는다.
- USB 3.x 연결 여부를 같이 본다.
- IMU는 켰다고 바로 RTAB-Map에서 잘 쓰이는 것은 아니다. `orientation`이 실제로 들어오는지 별도 확인이 필요하다.
