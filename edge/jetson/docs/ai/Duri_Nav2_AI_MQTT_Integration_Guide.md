# Duri Nav2 + AI Detection + MQTT Integration Guide

날짜: 2026-05-18  
범위: 실제 Duri 로봇, RealSense D435i, RTAB-Map/Nav2, YOLO/TensorRT, MQTT bridge

## 목표

이 문서는 자율주행 팀이 merge한 Duri 실물 Nav2 bringup 위에 AI 쓰레기 탐지와 MQTT 서버 보고를 붙이는 실행 흐름을 정리한다.

현재 목표는 아래 흐름을 end-to-end로 확인하는 것이다.

```text
RViz/Nav2 goal
  -> Duri 자율주행
  -> RealSense/YOLO 쓰레기 탐지
  -> /detected_objects
  -> detection_transformer
  -> /detected_objects_map
  -> trash_aggregator
  -> /confirmed_trash
  -> trash_event_bridge
  -> MQTT trash_detected
  -> Backend
```

오늘 기준으로 이미 검증된 부분은 `/detected_objects_map -> /confirmed_trash -> MQTT trash_detected`다. 새로 이어볼 부분은 실제 Nav2 bringup과 같은 RealSense stream을 AI pipeline이 함께 쓰는 것이다.

## 사용하는 launch 파일

### Navigation base launch

```text
edge/jetson/ros2_ws/src/trashbot_navigation/launch/duri_real_robot_bringup.launch.py
```

자율주행 팀이 만든 실제 Duri bringup의 중심 launch다.

주요 역할:

- RealSense Docker camera 실행
- Duri URDF/TF 실행
- RTAB-Map localization 실행
- map server 실행
- 필요하면 Nav2 실행
- 필요하면 `/cmd_vel -> motor` bridge 실행

기본 camera profile은 VSLAM 안정성을 위해 낮게 잡혀 있다.

```text
color_profile=424x240x15
depth_profile=424x240x15
```

하지만 담배꽁초처럼 작은 쓰레기는 640 이하에서 잘 안 잡혔고, 현재 YOLO TensorRT engine도 1024 입력 기준이다. 반대로 VSLAM/RTAB-Map은 낮은 해상도와 안정적인 FPS를 선호한다.

그래서 최종 목표는 camera profile 하나로 모든 노드가 같은 해상도를 쓰는 것이 아니라, RealSense driver를 한 번만 켜고 앞단 resize/relay node에서 목적별 topic을 나누는 것이다.

상세 설계:

```text
edge/jetson/docs/ai/VSLAM_Detection_Stream_Split_Guide.md
```

목표 구조:

```text
RealSense D435i driver
  -> 원본 RGB-D topics
      -> VSLAM용 resize/relay topics
      -> Detection용 high-res topics
```

현재는 `realsense_stream_splitter` 노드를 추가해 detection/VSLAM topic을 나눌 수 있다. 다만 실물 통합 중 splitter를 잠시 빼고 단순 검증해야 한다면, camera profile을 아래처럼 올려서 detection 우선으로 확인할 수 있다.

```text
color_profile=1280x720x30
depth_profile=848x480x30
```

이 설정은 최종 구조라기보다 "AI 탐지가 실제로 붙는지 먼저 확인하는 임시 검증 profile"에 가깝다.

### AI perception launch

```text
edge/jetson/ros2_ws/src/trashbot_perception/launch/ai_pipeline.launch.py
```

이 launch는 RealSense driver를 직접 켜지 않는다. 이미 실행 중인 camera topic을 구독해서 YOLO 탐지, map 좌표 변환, 확정 쓰레기 발행까지 수행한다.

주요 node:

- `realsense_3d_publisher`: RGB/depth topic을 구독하고 YOLO 결과를 `/detected_objects`로 발행
- `detection_transformer`: camera frame 좌표를 `map` 좌표로 변환해서 `/detected_objects_map` 발행
- `detection_visualizer`: RViz marker 발행
- `trash_aggregator`: 반복 확인된 쓰레기를 `/confirmed_trash`로 발행

### Stream splitter launch

```text
edge/jetson/ros2_ws/src/trashbot_perception/launch/realsense_stream_splitter.launch.py
```

RealSense 원본 stream을 목적별 topic으로 나누는 launch다.

주요 역할:

- detection용 topic은 원본 RGB-D를 그대로 relay한다.
- VSLAM용 topic은 RGB-D를 낮은 해상도로 resize한다.
- resize된 VSLAM camera_info의 intrinsic 값을 비율에 맞게 보정한다.

기본 출력:

```text
/camera/detection/color/image_raw
/camera/detection/aligned_depth_to_color/image_raw
/camera/detection/color/camera_info

/camera/vslam/color/image_raw
/camera/vslam/aligned_depth_to_color/image_raw
/camera/vslam/color/camera_info
```

### MQTT bridge

```text
ros2 run trashbot_mqtt_bridge trash_event_bridge
```

`/confirmed_trash`를 구독해서 서버 MQTT topic으로 `trash_detected`를 보낸다.

## 중요한 연결 원칙

### RealSense는 한 번만 켠다

Navigation bringup이 RealSense Docker camera를 켜면 AI pipeline은 같은 topic을 구독해야 한다.

```text
duri_real_robot_bringup.launch.py
  -> /camera/camera/color/image_raw
  -> /camera/camera/aligned_depth_to_color/image_raw
  -> /camera/camera/color/camera_info

ai_pipeline.launch.py
  -> 위 topic들을 subscribe
```

RealSense driver를 두 번 켜면 USB 장치 점유, topic 충돌, FPS 저하가 생길 수 있다.

나중에 resize/relay node가 들어오면 AI pipeline은 원본 `/camera/camera/...` 대신 detection 전용 topic을 구독한다.

```text
/camera/detection/color/image_raw
/camera/detection/aligned_depth_to_color/image_raw
/camera/detection/color/camera_info
```

VSLAM/RTAB-Map은 별도 resize topic을 구독한다.

```text
/camera/vslam/color/image_raw
/camera/vslam/aligned_depth_to_color/image_raw
/camera/vslam/color/camera_info
```

### map 좌표를 보내려면 TF가 살아 있어야 한다

MQTT로 보내는 `position`은 `/confirmed_trash`의 bbox center를 사용한다. 이 값은 `detection_transformer`가 `/detected_objects`를 `map` frame으로 변환한 뒤 만들어진다.

따라서 아래 TF가 이어져야 한다.

```text
map -> odom -> base_footprint -> base_link -> camera_link -> camera_color_optical_frame
```

확인:

```bash
ros2 run tf2_ros tf2_echo map camera_color_optical_frame
```

정상이라면 transform 값이 계속 출력된다.

### RTAB-Map이 map -> odom을 담당한다

`duri_real_robot_bringup.launch.py`에서 RTAB-Map localization을 켜면 RTAB-Map이 `map -> odom`을 publish한다.

이 상태에서 별도의 static `map -> odom`을 또 켜면 TF가 중복될 수 있다. 따라서 `duri_nav2_real_bringup.launch.py`를 따로 사용할 때는 `start_map_to_odom_tf:=false`가 필요하다.

다만 이 문서의 기본 흐름은 `duri_real_robot_bringup.launch.py` 하나를 navigation base로 사용하므로 별도 `duri_nav2_real_bringup.launch.py`를 추가로 실행하지 않는다.

## runtime 자료: DB와 saved map

실물 Nav2 goal 주행에는 RTAB-Map DB와 Nav2 saved map이 모두 필요하다.

```text
RTAB-Map DB:
  RTAB-Map localization이 카메라 입력으로 현재 위치를 찾을 때 사용

saved map .yaml/.pgm:
  Nav2 map_server가 /map occupancy grid를 publish할 때 사용
```

중요한 점:

```text
RTAB-Map DB만으로는 Nav2 map_server를 바로 띄울 수 없다.
Nav2 map_server에는 .yaml + .pgm saved map 세트가 필요하다.
```

현재 Jetson에서 확인된 최신 Duri RTAB-Map DB:

```text
/home/jetson/.ros/rtabmap/duri_mapping_pitch25_20260517_223127.db
```

이 DB는 Git에 올리지 않는다. Jetson 로컬 runtime artifact로 보관한다.

saved map은 아래처럼 `.yaml`과 `.pgm`이 같은 디렉터리에 함께 있어야 한다.

```text
/home/jetson/S14P31C205/edge/jetson/maps/duri_rtabmap_YYYYMMDD_HHMMSS.yaml
/home/jetson/S14P31C205/edge/jetson/maps/duri_rtabmap_YYYYMMDD_HHMMSS.pgm
```

`duri_nav2_empty.yaml/.pgm`은 smoke test용 빈 지도에 가깝다. 실물 goal 주행 검증에는 최신 실물 saved map을 사용하는 편이 맞다.

### saved map 저장

RTAB-Map이 `/rtabmap/map`을 publish 중일 때 저장한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

ros2 topic pub --once /cmd_vel geometry_msgs/msg/Twist "{}"

STAMP=$(date +%Y%m%d_%H%M%S)
MAP_BASE="/home/jetson/S14P31C205/edge/jetson/maps/duri_rtabmap_${STAMP}"
mkdir -p /home/jetson/S14P31C205/edge/jetson/maps

ros2 run nav2_map_server map_saver_cli \
  -t /rtabmap/map \
  -f "$MAP_BASE" \
  --fmt pgm \
  --mode trinary \
  --occ 0.65 \
  --free 0.25 \
  --ros-args \
  -p map_subscribe_transient_local:=true \
  -p save_map_timeout:=20.0

ls -lh "${MAP_BASE}.yaml" "${MAP_BASE}.pgm"
cat "${MAP_BASE}.yaml"
```

저장 후에는 `.yaml`과 `.pgm`을 반드시 세트로 보관한다. `.yaml` 안의 `image:` 값은 보통 `.pgm` 파일을 상대경로로 가리키므로 두 파일이 같은 위치에 있어야 한다.

## Jetson 공통 준비

모든 Jetson 터미널에서 먼저 실행한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4
```

AI detector는 `ultralytics`와 Jetson용 PyTorch가 필요하다.
현재 Jetson은 host Python이 아니라 아래 venv에 해당 의존성이 들어 있다.

```bash
cd /home/jetson/S14P31C205/edge/jetson
./.venv/bin/python - <<'PY'
for name in ['torch', 'ultralytics', 'cv2', 'rclpy']:
    __import__(name)
    print('OK', name)
PY
```

`trashbot_perception`을 다시 build해야 할 때는 venv를 활성화한 터미널에서 build한다.
그렇지 않으면 `realsense_3d_publisher`가 system Python으로 설치되어 `ModuleNotFoundError: ultralytics`가 날 수 있다.

```bash
cd /home/jetson/S14P31C205/edge/jetson
source .venv/bin/activate
cd ros2_ws
source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_perception
source install/setup.bash
```

## 터미널 1: Duri navigation base 실행

먼저 기존 프로세스를 정리한다.

```bash
pkill -INT -f 'realsense|robot_state_publisher|joint_state_publisher|rtabmap|rgbd|nav2|map_server|lifecycle_manager|cmd_vel_to_motor.py' || true
sleep 2
ros2 daemon stop
ros2 daemon start
```

Navigation base를 실행한다.

### A. resize/relay node를 붙인 권장 실행

RealSense driver는 high-res 원본을 만들고, RTAB-Map은 stream splitter가 만든 VSLAM용 topic을 구독한다.

실물 goal 주행에서는 최신 DB와 saved map을 명시한다.

```bash
DB=/home/jetson/.ros/rtabmap/duri_mapping_pitch25_20260517_223127.db
MAP=/home/jetson/S14P31C205/edge/jetson/maps/duri_rtabmap_YYYYMMDD_HHMMSS.yaml

ros2 launch trashbot_navigation duri_real_robot_bringup.launch.py \
  start_camera:=true \
  start_robot_tf:=true \
  start_rtabmap:=true \
  rtabmap_localization:=true \
  database_path:="$DB" \
  start_map_server:=true \
  map:="$MAP" \
  color_profile:=1280x720x30 \
  depth_profile:=848x480x30 \
  camera_preset:=light \
  camera_pitch:=0.436332 \
  rgb_topic:=/camera/vslam/color/image_raw \
  depth_topic:=/camera/vslam/aligned_depth_to_color/image_raw \
  camera_info_topic:=/camera/vslam/color/camera_info \
  detection_rate:=1 \
  max_features:=800 \
  topic_queue_size:=30 \
  sync_queue_size:=30 \
  approx_sync_max_interval:=0.20 \
  start_nav2:=true \
  start_motor_bridge:=false
```

`start_motor_bridge:=false`로 두는 이유는 motor bridge가 GPIO 권한 때문에 보통 `sudo -E`로 따로 실행되는 편이 안전하기 때문이다.

처음에는 로봇이 갑자기 움직이지 않도록 `start_motor_bridge:=false` 상태에서 topic/TF를 먼저 확인하고, 이후 motor bridge를 따로 켠다.

### B. resize/relay node 없이 임시 검증할 때

stream splitter 없이 바로 붙여야 하는 경우에는 navigation과 detection이 같은 원본 camera topic을 사용한다. 이 방식은 단순하지만, VSLAM에도 high-res 입력이 들어가므로 부하가 커질 수 있다.

```bash
DB=/home/jetson/.ros/rtabmap/duri_mapping_pitch25_20260517_223127.db
MAP=/home/jetson/S14P31C205/edge/jetson/maps/duri_rtabmap_YYYYMMDD_HHMMSS.yaml

ros2 launch trashbot_navigation duri_real_robot_bringup.launch.py \
  start_camera:=true \
  start_robot_tf:=true \
  start_rtabmap:=true \
  rtabmap_localization:=true \
  database_path:="$DB" \
  start_map_server:=true \
  map:="$MAP" \
  color_profile:=1280x720x30 \
  depth_profile:=848x480x30 \
  camera_preset:=light \
  camera_pitch:=0.436332 \
  start_nav2:=true \
  start_motor_bridge:=false
```

## 터미널 2: stream splitter 실행

Navigation base가 원본 camera topic을 만들면 stream splitter를 실행한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

ros2 launch trashbot_perception realsense_stream_splitter.launch.py \
  vslam_width:=640 \
  vslam_height:=480
```

정상 로그 예:

```text
stream splitter 시작: input=(/camera/camera/color/image_raw, /camera/camera/aligned_depth_to_color/image_raw) detection=(/camera/detection/color/image_raw, /camera/detection/aligned_depth_to_color/image_raw) vslam=(/camera/vslam/color/image_raw, /camera/vslam/aligned_depth_to_color/image_raw) vslam_size=640x480 detection_relay=True
stream splitter status: color=... depth=... camera_info=ok
```

출력 topic 확인:

```bash
ros2 topic list | grep -E 'camera/(detection|vslam)'
ros2 topic hz /camera/detection/color/image_raw
ros2 topic hz /camera/vslam/color/image_raw
ros2 topic echo /camera/detection/color/camera_info --once
```

`camera_info`에서 QoS mismatch가 나면 `realsense_3d_publisher`가 intrinsic을 못 받아 3D detection을 발행하지 못한다. 이 경우 splitter가 최신 코드인지 확인하고 다시 build한다.

## 터미널 3: motor bridge 실행

실제 로봇 이동이 필요한 시점에만 실행한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

./src/trashbot_navigation/scripts/start_duri_real_motor_bridge.sh
```

기본 속도는 매우 낮게 잡혀 있다.

```text
max_motor_speed=0.10
max_linear_speed_mps=0.04
max_angular_speed_radps=0.04
```

## 터미널 4: AI pipeline 실행

stream splitter가 detection topic을 publish하면 AI pipeline을 실행한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.15 \
  no_display:=true \
  color_topic:=/camera/detection/color/image_raw \
  depth_topic:=/camera/detection/aligned_depth_to_color/image_raw \
  camera_info_topic:=/camera/detection/color/camera_info
```

`no_display:=true`는 실물 통합 테스트에서 추천한다. OpenCV 화면 표시가 켜지면 GUI 갱신 비용 때문에 실제 FPS가 크게 떨어질 수 있다.

stream splitter 없이 임시로 원본 camera topic을 바로 구독하려면 아래처럼 실행한다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.15 \
  no_display:=true \
  color_topic:=/camera/camera/color/image_raw \
  depth_topic:=/camera/camera/aligned_depth_to_color/image_raw \
  camera_info_topic:=/camera/camera/color/camera_info
```

화면도 같이 보고 싶으면:

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  imgsz:=1024 \
  conf:=0.15 \
  no_display:=false \
  display_scale:=0.5 \
  display_every_n:=5
```

화면은 5프레임마다 갱신하지만 추론과 ROS publish는 매 프레임 수행한다.

## 터미널 5: MQTT trash_event_bridge 실행

서버 broker로 보낼 때는 서버 환경변수를 설정한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

export MQTT_HOST=echoturtle.kr
export MQTT_PORT=8883
export MQTT_USE_TLS=true
export MQTT_USERNAME=iot-server
export IOT_MQTT_PASSWORD='<backend-issued-password>'

export ROBOT_ID=turtle_small_001
export ROBOT_NAME="작은 거북이"
export PLOGGING_ID=plogging_real_nav_ai_001

ros2 run trashbot_mqtt_bridge trash_event_bridge
```

로컬 Docker broker로 테스트할 때는:

```bash
export MQTT_HOST=localhost
export MQTT_PORT=1883
export MQTT_USE_TLS=false
export MQTT_USERNAME=
unset IOT_MQTT_PASSWORD
```

## 터미널 6: confirmed trash를 Nav2 goal 후보로 변환

`/confirmed_trash`가 `map` 좌표로 나오면, 아래 노드가 쓰레기 바로 위가 아니라 쓰레기 앞 접근 지점을 계산한다.

기본 실행은 안전을 위해 `/goal_pose`를 바로 publish하지 않고 후보 pose와 RViz marker만 publish한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

ros2 launch trashbot_navigation confirmed_trash_to_nav_goal.launch.py \
  publish_goal:=false \
  approach_distance_m:=0.45 \
  close_enough_m:=0.35 \
  republish_period_s:=1.0
```

확인 topic:

```bash
ros2 topic echo /trash/nav_goal_candidate --once
ros2 topic echo /trash/nav_goal_markers --once
```

RViz에서 `/trash/nav_goal_markers`는 주황색 구를 실제 쓰레기 위치에, 파란색 화살표를 접근 goal 후보 위치에 표시한다. `/trash/nav_goal_candidate`는 쓰레기 위치가 아니라 접근 goal 후보 pose다. `republish_period_s:=1.0`이면 마지막 후보와 marker snapshot을 1초마다 다시 publish하므로 RViz를 늦게 켜도 마커가 다시 보인다.

후보 위치가 RViz에서 맞고, 모터 브릿지를 꺼 둔 안전 상태에서만 실제 Nav2 goal 발행을 켠다.

```bash
ros2 launch trashbot_navigation confirmed_trash_to_nav_goal.launch.py \
  publish_goal:=true \
  approach_distance_m:=0.45 \
  close_enough_m:=0.35
```

주의:

- `publish_goal:=true`는 `/goal_pose`를 publish한다.
- Nav2와 motor bridge가 모두 살아 있으면 로봇이 움직일 수 있다.
- `map -> base_footprint` TF가 없으면 goal 후보를 계산하지 않는다.
- `/confirmed_trash`는 `map` frame이어야 한다.

## Laptop: RViz/Nav2 goal 모니터

노트북에서 RViz monitor를 실행한다.

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0

./src/trashbot_navigation/scripts/run_laptop_rviz_monitor.sh --restart
```

RViz에서 `2D Goal Pose`를 찍으면 Nav2가 `/cmd_vel`을 만들고, motor bridge가 이를 모터 명령으로 변환한다.

## topic 확인

Jetson 또는 노트북에서 확인한다.

```bash
ros2 topic list | grep -E 'camera|odom|map|cmd_vel|detected|confirmed|trash|marker|goal'
```

기대 topic:

```text
/camera/camera/color/image_raw
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/color/camera_info
/camera/detection/color/image_raw
/camera/detection/aligned_depth_to_color/image_raw
/camera/detection/color/camera_info
/camera/vslam/color/image_raw
/camera/vslam/aligned_depth_to_color/image_raw
/camera/vslam/color/camera_info
/odom
/map
/cmd_vel
/detected_objects
/detected_objects_map
/detection_markers
/confirmed_trash
/trash/nav_goal_candidate
/trash/nav_goal_markers
```

Nav2/RTAB-Map runtime 자료 확인:

```bash
test -f "$DB" && echo "DB OK: $DB" || echo "DB MISSING: $DB"
test -f "$MAP" && echo "MAP YAML OK: $MAP" || echo "MAP YAML MISSING: $MAP"
test -f "$(dirname "$MAP")/$(grep '^image:' "$MAP" | awk '{print $2}')" && echo "MAP PGM OK" || echo "MAP PGM MISSING"
```

탐지 흐름 확인:

```bash
ros2 topic echo /detected_objects --once
ros2 topic echo /detected_objects_map --once
ros2 topic echo /confirmed_trash
ros2 topic echo /trash/nav_goal_candidate --once
```

MQTT bridge 기대 로그:

```text
trash_event_bridge 시작: /confirmed_trash -> eco-turtle/robots/turtle_small_001/events
trash_detected publish: message_id=... trash_id=... type=... conf=... mid=...
```

## 추천 테스트 시나리오

처음부터 완전 자동 수거까지 붙이지 말고, 아래 순서로 나누어 확인한다.

1. RViz에서 짧은 Nav2 goal을 찍는다.
2. Duri가 goal 근처까지 이동하는지 확인한다.
3. goal 앞에 쓰레기를 두고 RealSense/YOLO가 탐지하는지 확인한다.
4. `/detected_objects_map`에 map 좌표가 나오는지 확인한다.
5. `/confirmed_trash`가 발행되는지 확인한다.
6. `trash_event_bridge` 로그에서 `trash_detected publish`를 확인한다.
7. 백엔드 또는 인프라 팀 로그에서 같은 `message_id`/`trash_id`가 도착했는지 확인한다.
8. `confirmed_trash_to_nav_goal`을 `publish_goal:=false`로 실행해 쓰레기 접근 goal 후보가 맞는지 확인한다.
9. 안전 상태에서만 `publish_goal:=true`로 바꿔 `/goal_pose` 자동 발행을 확인한다.
10. 도착/처리 상태 보고는 임시 MQTT publish 또는 이후 `trash_task_coordinator` 구현으로 자동화한다.

## 성능 관련 판단

### 왜 1024 입력을 유지하나

담배꽁초와 병뚜껑은 작은 객체라서 640 입력에서는 탐지율이 크게 떨어졌다. 현재 실제 로봇 테스트에서도 1024 정도는 되어야 가까운 담배꽁초가 잡혔다.

따라서 탐지 검증 기준은 우선 `imgsz=1024`로 둔다.

### 왜 화면을 끄나

이전에 `--no-display` 없이 실행했을 때 화면 갱신 때문에 체감 FPS가 1~3까지 떨어졌다. `--no-display`를 켜면 추론 로그 기준 훨씬 안정적으로 동작했다.

통합 테스트에서는:

```text
no_display=true
```

디버깅용으로만:

```text
no_display=false, display_every_n=5
```

### VSLAM과 detection profile 충돌

VSLAM은 낮은 해상도와 안정적인 FPS를 선호하고, 작은 쓰레기 탐지는 높은 RGB 해상도를 선호한다.

장기 구조는 아래처럼 나누는 것이 좋다. 이 내용은 [VSLAM Detection Stream Split Guide](VSLAM_Detection_Stream_Split_Guide.md)에 더 자세히 정리되어 있다.

```text
RealSense driver
  -> VSLAM용 resize/relay topic
  -> Detection용 high-res RGB + aligned depth topic
```

현재 통합 테스트에서는 driver를 한 번만 켜고, resize/relay node가 아직 없으면 필요한 경우 camera profile을 바꿔가며 안정성을 비교한다.

비교 후보:

| 목적 | color profile | depth profile | YOLO imgsz |
|---|---|---|---|
| 작은 객체 탐지 우선 | `1280x720x30` | `848x480x30` | `1024` |
| VSLAM 안정성 우선 | `848x480x30` | `848x480x30` | `1024` |
| 저부하 smoke test | `640x480x15` | `640x480x15` | `640` 또는 `1024` |

## 완료 기준

- 최신 RTAB-Map DB가 존재한다.
- 최신 saved map `.yaml/.pgm`이 존재하고 `map_server`가 이를 사용한다.
- Duri bringup에서 camera, odom, map, TF가 올라온다.
- RViz에서 Nav2 goal을 찍으면 로봇이 이동한다.
- AI pipeline이 같은 camera topic을 구독해서 `/detected_objects`를 발행한다.
- `detection_transformer`가 map 좌표의 `/detected_objects_map`을 발행한다.
- `trash_aggregator`가 `/confirmed_trash`를 발행한다.
- `confirmed_trash_to_nav_goal`이 `/trash/nav_goal_candidate`를 발행한다.
- 안전 모드에서 `publish_goal:=true`일 때 `/goal_pose`가 발행된다.
- `trash_event_bridge`가 MQTT `trash_detected`를 publish한다.
- 백엔드에서 같은 `message_id`, `trash_id`, `position`을 확인한다.

## 다음 작업 후보

이 문서의 흐름은 `/confirmed_trash -> /goal_pose` 1차 자동 연결까지 포함한다.
이후 완전 자동 수거/작업 배분을 위해서는 별도 coordinator node가 필요하다.

후보:

- `trash_task_coordinator`
  - `/confirmed_trash` 또는 MQTT detection event를 받아 queue 관리
  - Duri/Mari 역할 분배
  - 여러 쓰레기 후보의 우선순위 결정
  - 도착 판정과 재시도/취소 처리
  - 도착/처리 상태 MQTT publish
- image upload pipeline
  - presigned URL 발급
  - S3 PUT
  - `trash_detected.data.image_url` 포함
