# Duri Nav2 Mari Baseline Transfer Analysis

## 결론

- `S14P31C205-1252`의 판단 결과, 현재 repo에는 아직 전용 `trashbot_navigation`/Nav2 launch/config 패키지가 없다.
- 기존 Mari 기준선은 `Gazebo spawn`, `/cmd_vel`, `/odom`, RGB-D camera, IMU, RTAB-Map, local EKF까지 구성되어 있다.
- Duri 단일 Gazebo 실행은 prefix 없이 `/cmd_vel`, `/odom`, `/camera/...`, `/imu/data`, `odom -> base_footprint`를 만들 수 있으므로 Mari 기준 launch/config를 가장 적게 바꿔 재사용할 수 있다.
- Mari/Duri 동시 실행에서 Duri는 `/duri` topic prefix와 `duri/` TF frame prefix를 쓰므로, 기존 Mari 기준 launch/config를 그대로 쓰면 Nav2/RTAB-Map 입력이 맞지 않는다.
- 따라서 다음 Task는 먼저 **Duri 단일 Gazebo + unprefixed topic/TF** 기준으로 Nav2 bringup 전제 조건을 확인하고, 동시 다중 로봇 Nav2는 이후 별도 namespace-aware 작업으로 분리한다.

## 확인한 기존 Mari 기준 파일

### Gazebo와 robot model

| 구분 | 기존 파일 | 현재 역할 | Duri 적용 판단 |
| --- | --- | --- | --- |
| Mari Gazebo wrapper | `trashbot_description/launch/gazebo_mari_realsense_light.launch.py` | Mari camera test world, RealSense-light camera preset | `gazebo_duri_realsense_light.launch.py`로 대체 |
| Mari Gazebo core | `trashbot_description/launch/gazebo_mari.launch.py` | `mari.urdf.xacro` 렌더링, spawn, robot_state_publisher 실행 | `gazebo_duri.launch.py`로 대체 |
| Mari URDF | `trashbot_description/urdf/mari.urdf.xacro` | `/cmd_vel`, `/odom`, `/camera/...`, `/imu/data` publish | `duri.urdf.xacro`로 대체 |
| Mari world | `mari_camera_test.world`, `mari_large_park_test.world` | camera/RTAB-Map/Gazebo 검증 world | Duri 전용은 `duri_camera_test.world`가 있고, Nav2 smoke test용 world는 추가 검토 필요 |

### RTAB-Map과 local odom

| 구분 | 기존 파일 | 현재 역할 | Duri 적용 판단 |
| --- | --- | --- | --- |
| RTAB-Map base launch | `trashbot_description/launch/mari_rtabmap.launch.py` | RGB-D, camera_info, odom topic을 `rtabmap_launch`에 전달 | 단일 Duri는 기본 topic이 같으면 재사용 가능하나 이름은 Duri/generic wrapper로 분리 권장 |
| RealSense-light RTAB-Map | `mari_rtabmap_realsense_light.launch.py` | `/odom` 입력 RTAB-Map baseline | 단일 Duri smoke에는 재사용 가능 |
| local odom RTAB-Map | `mari_rtabmap_realsense_light_local_odom.launch.py` | `/odometry/local` 입력 RTAB-Map | 단일 Duri smoke에는 재사용 가능 |
| encoder+IMU wrapper | `mari_rtabmap_realsense_light_encoder_imu.launch.py` | tuned EKF + RTAB-Map wrapper | Duri 센서 위치/질량 차이를 반영하기 전에는 그대로 확정값으로 쓰지 않음 |

### Localization

| 구분 | 기존 파일 | 현재 역할 | Duri 적용 판단 |
| --- | --- | --- | --- |
| Gazebo odom to encoder | `trashbot_localization/launch/mari_gazebo_encoder_odom.launch.py` | `/odom -> /motor/encoder_ticks -> /wheel/odometry` mock bridge | 단일 Duri는 topic이 같아서 재사용 가능, 파라미터 이름은 generic화 권장 |
| EKF local | `trashbot_localization/launch/mari_ekf_local.launch.py` | `/wheel/odometry`, `/imu/data`를 `/odometry/local`로 fusion | 단일 Duri는 frame/topic이 같으면 재사용 가능 |
| Gazebo encoder config | `config/encoder_odom_gazebo.yaml` | Mari track width/radius 기준 mock encoder 파라미터 | Duri는 track geometry가 달라 재산정 필요 |
| EKF Gazebo config | `config/ekf_local_gazebo_encoder_only.yaml` | Gazebo mock encoder-only local EKF | 단일 Duri smoke에는 임시 재사용 가능, 최종 Duri profile은 별도 YAML 권장 |

## Duri 쪽 현재 기준

### 단일 Duri 실행

`gazebo_duri_realsense_light.launch.py`와 `gazebo_duri.launch.py`는 Duri 단일 실행 기준이다.
이 경로는 `duri.urdf.xacro`를 prefix 없이 렌더링한다.

정상 기대값:

```text
/cmd_vel
/odom
/imu/data
/camera/camera/color/image_raw
/camera/camera/aligned_depth_to_color/image_raw
odom -> base_footprint -> base_link
```

이 구성이 중요한 이유는 기존 Mari 기준 RTAB-Map, EKF, 이후 Nav2 config가 대부분 unprefixed topic/frame을 전제로 하기 때문이다.

### Mari/Duri 동시 실행

`gazebo_mari_duri_realsense_light.launch.py`는 multi-robot visual/topic/TF 분리 검증용이다.
Duri는 아래처럼 prefix가 붙는다.

```text
/duri/cmd_vel
/duri/odom
/duri/imu/data
/duri/camera/camera/color/image_raw
duri/odom -> duri/base_footprint -> duri/base_link
```

이 경로는 다중 로봇 충돌을 피하는 데는 맞지만, 현재 Mari 기준 launch/config를 그대로 재사용하는 Nav2 smoke test에는 맞지 않는다.

## Duri 적용 항목 분류

### 그대로 재사용 가능

- Gazebo planar movement 구조
  - `/cmd_vel` 입력
  - `/odom` 출력
  - `odom -> base_footprint` TF
- RealSense-light camera preset
  - `15 Hz`
  - `424x240`
  - camera visualization off
- RTAB-Map RGB-D topic contract
  - `/camera/camera/color/image_raw`
  - `/camera/camera/aligned_depth_to_color/image_raw`
  - `/camera/camera/color/camera_info`
- RTAB-Map sync/tuning 초기값
  - `approx_sync:=true`
  - `qos:=2`
  - `detection_rate:=2~3`
  - `approx_sync_max_interval:=0.05~0.08`

### Duri용으로 교체해야 함

- Robot model
  - `mari.urdf.xacro` -> `duri.urdf.xacro`
- Gazebo world
  - `mari_camera_test.world` -> `duri_camera_test.world` 또는 새 Nav2 smoke test world
- Mesh
  - 기본값은 `duri_visual_mesh_without_housing.stl`
- Evidence/output path
  - Mari asset 경로가 아니라 Duri/Nav2 전용 asset 경로 사용
- 문서/launch 이름
  - `mari_*` 이름을 그대로 쓰면 재현 시 혼동되므로 Duri wrapper 또는 generic wrapper 추가 권장

### 재산정 또는 별도 profile이 필요한 항목

- `encoder_odom_gazebo.yaml`
  - 현재 `track_width_m: 0.137553`, `effective_wheel_radius_m: 0.021`은 Mari 기준이다.
  - Duri는 `duri.urdf.xacro`의 `track_center_y=0.109858`이므로 track separation 후보는 `0.219716 m`이다.
  - effective wheel/track radius는 Duri 기준으로 따로 확정해야 한다.
- EKF covariance
  - Duri 질량, track geometry, Gazebo 동작 특성이 Mari와 다르므로 최종값은 별도 검증이 필요하다.
- Nav2 footprint / robot radius
  - Duri 외형이 Mari보다 크므로 costmap footprint를 별도 지정해야 한다.
- Saved map
  - repo 안에는 Nav2용 `.yaml/.pgm` saved map이 아직 확인되지 않았다.
  - RTAB-Map DB 증빙은 있지만, Nav2 `map_server`가 바로 읽는 occupancy map asset은 별도 생성/저장이 필요하다.

## Nav2 관점의 현재 gap

현재 repo에서 확인한 gap은 아래와 같다.

```text
없음:
- trashbot_navigation package
- nav2 bringup launch
- nav2 params YAML
- map_server용 saved map YAML/PGM
- RViz goal 주행용 Nav2 RViz config
```

즉, 다음 작업은 기존 Mari Nav2 파일을 단순 복사하는 것이 아니라,
현재 repo에 없는 Nav2 bringup 산출물을 Duri 기준으로 최소 구성해야 한다.

## 추천 구현 순서

### 1단계: Duri 단일 Gazebo 전제 확인

목적은 Duri가 기존 Mari 기준 unprefixed contract를 만족하는지 확인하는 것이다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_description gazebo_duri_realsense_light.launch.py \
  gui:=true \
  verbose:=false
```

확인:

```bash
ros2 topic list -t | sort | grep -E 'cmd_vel|odom|imu|camera|tf'
ros2 run tf2_ros tf2_echo odom base_footprint
```

### 2단계: Duri용 wrapper 작성

기존 Mari launch를 바로 실행할 수도 있지만, 파일명이 `mari_*`이면 작업 이력이 꼬인다.
따라서 다음 파일을 만드는 편이 낫다.

```text
trashbot_description/launch/duri_rtabmap_realsense_light.launch.py
trashbot_description/launch/duri_rtabmap_realsense_light_local_odom.launch.py
trashbot_localization/launch/duri_gazebo_encoder_odom.launch.py
trashbot_localization/config/encoder_odom_gazebo_duri.yaml
```

### 3단계: Nav2 최소 package 작성

현재 repo에는 전용 Nav2 package가 없으므로 아래 패키지를 추가하는 것이 자연스럽다.

```text
trashbot_navigation/
  launch/duri_nav2_bringup.launch.py
  config/nav2_duri_gazebo.yaml
  maps/
  rviz/
```

초기 smoke test는 아래 기준을 권장한다.

```text
map frame: map
odom frame: odom
base frame: base_footprint
cmd_vel: /cmd_vel
odom: /odom 또는 /odometry/local
camera obstacle input: 1차에서는 제외 가능
```

### 4단계: multi-robot Nav2는 뒤로 분리

`/duri` namespace와 `duri/` TF frame prefix를 쓰는 동시 실행 환경은 다음 이유로 별도 작업이 필요하다.

- Nav2 node namespace 분리 필요
- `cmd_vel`, `odom`, `scan/pointcloud`, lifecycle node remap 필요
- `map -> duri/odom -> duri/base_footprint` 체인 검토 필요
- RViz config도 namespace-aware로 분리 필요

따라서 `S14P31C205-1253`에서는 단일 Duri bringup부터 진행한다.

## 1252 판정

- 기존 Mari 기준선은 Duri 적용에 쓸 수 있다.
- 단, 바로 multi-robot Duri namespace에 붙이는 방식은 피한다.
- Duri 단일 실행은 topic/frame contract가 Mari와 같으므로 첫 Nav2 smoke test에 가장 적합하다.
- 실제 개발 Task `S14P31C205-1253`의 첫 산출물은 Duri 단일 Gazebo 기준의 RTAB-Map/localization wrapper와 최소 Nav2 bringup이어야 한다.
