# Duri Nav2 Object Detection Handoff

## 결론

Duri는 현재 RTAB-Map 기반 위치추정과 Nav2 목표 주행까지 검증된 상태다. 객체인식 팀이 이어받아야 할 핵심 연결 지점은 아래 파이프라인이다.

```text
RealSense color/depth/camera_info
-> realsense_3d_publisher
-> /detected_objects              camera_color_optical_frame 기준
-> detection_transformer
-> /detected_objects_map          map 기준
-> trash_aggregator
-> /confirmed_trash               map 기준, 중복 제거 및 확정 결과
```

단, 실시간 장애물 회피는 아직 객체인식 결과와 Nav2 costmap에 연결되어 있지 않다. 현재 Nav2는 저장된 2D map과 RTAB-Map 위치추정을 기반으로 목표점까지 이동하는 단계이며, local costmap에는 depth obstacle layer가 아직 없다.

---

## 대상

이 문서는 객체인식 담당 팀원이 Duri 실물 주행 환경에서 아래 작업을 이어받기 위한 자료다.

- D435i RGB-D 카메라 토픽 확인
- YOLO 기반 쓰레기 탐지 노드 실행
- 탐지 좌표를 `map` 좌표계로 변환
- 여러 프레임의 탐지를 하나의 확정 쓰레기 후보로 병합
- 이후 Nav2 goal 또는 수거 행동으로 연결하기 전 필요한 계약 확인

---

## 먼저 알아야 하는 용어

- `RGB-D`: RGB 영상과 depth 영상을 같이 쓰는 방식이다. depth는 각 픽셀의 거리값이다.
- `RTAB-Map`: 카메라 영상으로 위치추정과 지도 생성을 하는 SLAM 패키지다.
- `Nav2`: ROS2의 자율주행 스택이다. 지도, 현재 위치, 목표점을 받아 경로와 속도 명령을 만든다.
- `TF`: ROS에서 좌표계 사이의 위치/회전 관계를 나타내는 변환 트리다.
- `camera_color_optical_frame`: RealSense color 카메라의 광학 좌표계다. 객체 탐지의 3D 좌표가 처음 생기는 기준 좌표계다.
- `map`: 전역 지도 좌표계다. Nav2 목표점과 저장된 쓰레기 위치는 최종적으로 이 좌표계에 있어야 한다.
- `costmap`: Nav2가 장애물과 이동 가능 영역을 판단하기 위해 쓰는 2D 비용 지도다.

---

## 현재 상태 요약

### 완료된 것

- Duri 실물에서 RTAB-Map으로 지도를 새로 따고 저장하는 절차가 정리되어 있다.
- 최신 saved map과 대응 RTAB-Map DB를 사용해 Nav2 목표 주행이 동작하는 것을 확인했다.
- `nav2_duri_real.yaml`은 Duri 실물 주행에 맞춰 저속 주행 중심으로 조정되어 있다.
- Duri 크기 기준으로 Nav2 `robot_radius`는 `0.45m`로 반영되어 있다.
- RealSense RGB-D 토픽은 실물에서 약 15Hz 수준으로 확인된 적이 있다.
- 객체인식 패키지에는 RGB-D 기반 3D 탐지, map 좌표 변환, 중복 병합 노드가 이미 있다.

### 아직 안 된 것

- 객체 탐지 결과가 Nav2 goal로 자동 변환되지는 않는다.
- `/confirmed_trash`가 백엔드 API나 수거 행동 노드로 연결되어 있지 않다.
- 실시간 장애물 회피용 depth obstacle layer가 Nav2 local costmap에 연결되어 있지 않다.
- encoder + IMU 기반 EKF odometry는 아직 주행 기본 경로로 확정되지 않았다.

---

## 중요한 경로

### 제품 GitLab 경로

```text
/home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson
```

### Jetson 실기 경로

```text
/home/jetson/S14P31C205/edge/jetson
/home/jetson/S14P31C205/edge/jetson/ros2_ws
```

### Duri Nav2/RTAB-Map 관련 파일

```text
edge/jetson/ros2_ws/src/trashbot_navigation/launch/duri_real_robot_bringup.launch.py
edge/jetson/ros2_ws/src/trashbot_navigation/launch/duri_real_laptop_monitor.launch.py
edge/jetson/ros2_ws/src/trashbot_navigation/config/nav2_duri_real.yaml
edge/jetson/ros2_ws/src/trashbot_navigation/scripts/start_duri_real_mapping_stack.sh
edge/jetson/ros2_ws/src/trashbot_navigation/scripts/start_duri_real_motor_bridge.sh
edge/jetson/ros2_ws/src/trashbot_navigation/scripts/check_laptop_duri_mapping_stack.sh
edge/jetson/docs/navigation/Duri_Real_Nav2_Goal_Drive_Guide.md
```

### 객체인식 관련 파일

```text
edge/jetson/ros2_ws/src/trashbot_perception/launch/ai_pipeline.launch.py
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/realsense_3d_publisher.py
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/detection_transformer.py
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/trash_aggregator.py
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/detection_visualizer.py
edge/jetson/ros2_ws/src/trashbot_perception/trashbot_perception/mock_detection_publisher.py
```

---

## 현재 Duri Nav2 실행 구조

Nav2 목표 주행은 아래 흐름으로 본다.

```text
RTAB-Map localization
-> map -> odom -> base_footprint TF
-> map_server saved map
-> planner_server /plan
-> controller_server /cmd_vel_nav
-> velocity_smoother /cmd_vel
-> cmd_vel_to_motor
-> MDD10A motor driver
```

중요한 토픽:

```text
/map                         saved map, nav_msgs/OccupancyGrid
/rtabmap/map                 RTAB-Map live map, nav_msgs/OccupancyGrid
/rtabmap/odom_info           RTAB-Map visual odometry 상태
/plan                        Nav2 global plan
/local_plan                  Nav2 local plan
/cmd_vel_nav                 controller_server 출력
/cmd_vel                     motor bridge 입력
/navigate_to_pose            RViz 2D Goal action
```

판단 기준:

```text
/rtabmap/odom_info lost: false
map -> base_footprint TF가 이어짐
/controller_server, /planner_server, /bt_navigator active
/cmd_vel_nav 또는 /cmd_vel에 nonzero 값이 나옴
```

---

## 객체인식 토픽 계약

| 단계 | 토픽 | 타입 | frame_id | 설명 |
| --- | --- | --- | --- | --- |
| 카메라 RGB | `/camera/camera/color/image_raw` | `sensor_msgs/msg/Image` | 카메라 frame | YOLO 입력 영상 |
| 카메라 depth | `/camera/camera/aligned_depth_to_color/image_raw` | `sensor_msgs/msg/Image` | 카메라 frame | bbox 중심 거리 계산 |
| 카메라 파라미터 | `/camera/camera/color/camera_info` | `sensor_msgs/msg/CameraInfo` | 카메라 frame | 픽셀 좌표를 3D로 바꾸는 내부 파라미터 |
| 3D 탐지 | `/detected_objects` | `vision_msgs/msg/Detection3DArray` | `camera_color_optical_frame` | 카메라 기준 객체 3D 위치 |
| map 변환 탐지 | `/detected_objects_map` | `vision_msgs/msg/Detection3DArray` | `map` | 지도 기준 객체 위치 |
| 확정 쓰레기 | `/confirmed_trash` | `vision_msgs/msg/Detection3DArray` | `map` | 여러 번 관측되어 확정된 쓰레기 |
| 생존 신호 | `/trash_detector/heartbeat` | `std_msgs/msg/Header` | `trash_detector` | 탐지가 없어도 노드 생존 확인 |

객체인식 팀이 다른 YOLO 노드를 쓰더라도 최소한 아래 형식은 맞춰야 한다.

```text
topic: /detected_objects
type: vision_msgs/msg/Detection3DArray
header.frame_id: camera_color_optical_frame
detection.bbox.center.position: 카메라 기준 3D 위치, meter 단위
detection.results[0].hypothesis.class_id: yolo class label
detection.results[0].hypothesis.score: confidence
```

---

## trashbot_perception 노드별 역할

### 1. realsense_3d_publisher

역할:

```text
RealSense color image에서 YOLO 탐지
-> bbox 중심의 aligned depth 추출
-> camera_info로 3D 위치 계산
-> /detected_objects 발행
```

입력:

```text
/camera/camera/color/image_raw
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/color/camera_info
```

출력:

```text
/detected_objects
/trash_detector/heartbeat
```

주의:

- `align_depth.enable:=true`가 필수다.
- 기본 depth 유효 범위는 `0.3m ~ 3.0m`다.
- depth가 0이거나 범위 밖이면 `/detected_objects`를 발행하지 않는다.
- 탐지가 없어도 `/trash_detector/heartbeat`는 1Hz로 나온다.
- 기본 모델 경로는 패키지 내부 `models/yolo26n.pt`로 되어 있으므로, 실제 모델 파일 존재 여부를 먼저 확인해야 한다.

### 2. detection_transformer

역할:

```text
/detected_objects camera_color_optical_frame 좌표
-> TF lookup
-> /detected_objects_map map 좌표
```

필수 TF:

```text
map -> odom -> base_footprint -> base_link -> camera_link -> camera_color_frame -> camera_color_optical_frame
```

확인 명령:

```bash
timeout 5 ros2 run tf2_ros tf2_echo map camera_color_optical_frame
timeout 5 ros2 run tf2_ros tf2_echo map base_footprint
```

주의:

- RTAB-Map이 lost 상태이면 `map` TF가 끊길 수 있다.
- 카메라 mount 각도와 URDF `camera_pitch`가 맞지 않으면 map 좌표로 변환된 쓰레기 위치가 틀어진다.
- 현재 Duri launch 기본 `camera_pitch`는 `0.436332 rad`, 즉 약 25도다. 실제 카메라 각도를 바꾸면 맵/DB/TF 전제를 다시 확인해야 한다.

### 3. trash_aggregator

역할:

```text
/detected_objects_map 여러 프레임 관측
-> 같은 클래스 + 가까운 위치를 같은 객체로 병합
-> N회 누적되면 /confirmed_trash 발행
```

기본값:

```text
distance_threshold_m: 0.5
confirm_threshold_n: 3
robot_short: duri
```

`trash_id` 형식:

```text
trash_{YYYYMMDD}_{robot_short}_{NNNNNN}
예: trash_20260518_duri_000001
```

현재 class label 매핑:

```text
cigarette   -> CIGARETTE_BUTT
bottle      -> PLASTIC_BOTTLE
can         -> CAN
cup         -> CUP
paper       -> PAPER
plastic_bag -> PLASTIC_BAG
그 외       -> UNKNOWN_TRASH
```

주의:

- `/confirmed_trash`는 같은 객체가 3회 이상 들어와야 나온다.
- 현재 출력은 임시로 `vision_msgs/Detection3DArray`를 재사용한다.
- `hypothesis.class_id` 안에 `TRASH_TYPE:trash_id` 형식으로 들어간다.
- 백엔드/API용 커스텀 메시지는 아직 확정되지 않았다.

---

## Jetson에서 Duri Nav2 + RTAB-Map 시작

최신 saved map과 최신 RTAB-Map DB를 써서 시작하는 기본 명령이다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

MAP=$(ls -t /home/jetson/S14P31C205/edge/jetson/maps/duri_rtabmap_*.yaml | head -n1)
DB=$(ls -t /home/jetson/.ros/rtabmap/duri_mapping*.db | head -n1)

echo "MAP=$MAP"
echo "DB=$DB"

ros2 launch trashbot_navigation duri_real_robot_bringup.launch.py \
  start_camera:=true \
  start_robot_tf:=true \
  start_rtabmap:=true \
  rtabmap_localization:=true \
  database_path:="$DB" \
  start_map_server:=true \
  map:="$MAP" \
  start_nav2:=true \
  start_motor_bridge:=false \
  color_profile:=424x240x15 \
  depth_profile:=424x240x15 \
  camera_preset:=light \
  camera_pitch:=0.436332 \
  detection_rate:=1 \
  max_features:=800 \
  topic_queue_size:=30 \
  sync_queue_size:=30 \
  approx_sync_max_interval:=0.20
```

모터 브릿지는 GPIO 권한 때문에 별도 터미널에서 실행하는 것이 안전하다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

DURI_MIN_MOTOR_SPEED=0.12 \
DURI_MAX_MOTOR_SPEED=0.20 \
DURI_MAX_LINEAR_SPEED_MPS=0.08 \
DURI_MAX_ANGULAR_SPEED_RADPS=0.08 \
DURI_CMD_TIMEOUT_S=0.4 \
src/trashbot_navigation/scripts/start_duri_real_motor_bridge.sh
```

---

## 객체인식 파이프라인 실행

Nav2/RTAB-Map이 살아 있고 camera topic과 TF가 확인된 뒤 실행한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

ros2 launch trashbot_perception ai_pipeline.launch.py
```

실물 Jetson에서는 모델 경로를 명시하는 실행을 우선 권장한다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/path/to/model.pt \
  conf:=0.25 \
  imgsz:=320 \
  device:=cuda \
  no_display:=true \
  target_frame:=map \
  robot_short:=duri \
  distance_threshold_m:=0.5 \
  confirm_threshold_n:=3
```

부분 실행이 필요하면 launch 인자로 단계별 노드를 끌 수 있다.

```bash
# detector만 끄고, 외부 YOLO 노드가 /detected_objects를 발행하는 경우
ros2 launch trashbot_perception ai_pipeline.launch.py \
  start_detector:=false \
  start_transformer:=true \
  start_aggregator:=true \
  start_visualizer:=true \
  target_frame:=map
```

개별 노드로 나눠서 볼 때:

```bash
ros2 run trashbot_perception realsense_3d_publisher --no-display --ros-args --log-level info
ros2 run trashbot_perception detection_transformer --target-frame map --ros-args --log-level info
ros2 run trashbot_perception trash_aggregator --ros-args -p robot_short:=duri --log-level info
```

모델 파일을 직접 지정해야 하면:

```bash
ros2 run trashbot_perception realsense_3d_publisher \
  --no-display \
  --model /path/to/model.pt \
  --conf 0.25 \
  --imgsz 320 \
  --device cuda
```

TensorRT engine을 쓰는 경우:

```bash
ros2 run trashbot_perception realsense_3d_publisher \
  --no-display \
  --model /path/to/model.engine \
  --conf 0.25 \
  --imgsz 320
```

---

## 노트북 RViz/모니터링

노트북에서 RViz를 열어 Duri 위치, map, RTAB live map, plan을 본다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

ros2 launch trashbot_navigation duri_real_laptop_monitor.launch.py
```

객체인식 토픽까지 같이 볼 때:

```bash
ros2 topic list -t | grep -E 'camera|detected|confirmed|trash|rtabmap|tf'
ros2 topic echo /trash_detector/heartbeat --once
ros2 topic echo /detected_objects --once
ros2 topic echo /detected_objects_map --once
ros2 topic echo /confirmed_trash --once
```

---

## 객체인식 파이프라인 한 번에 진단

`duri_perception_pipeline_probe`는 읽기 전용 진단 노드다. 카메라, detector heartbeat, `/detected_objects`, `/detected_objects_map`, `/confirmed_trash`, RTAB-Map odom 상태, 주요 TF를 같이 본다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

ros2 run trashbot_perception duri_perception_pipeline_probe \
  --watch 30 \
  --target-frame map \
  --camera-frame camera_color_optical_frame
```

출력 해석:

```text
Camera RGB-D topics are missing
-> RealSense launch 또는 네트워크 DDS 확인

Detector heartbeat is missing
-> ai_pipeline 또는 realsense_3d_publisher 미실행

Detector is alive but no /detected_objects arrived
-> 모델 경로, class 필터, confidence, depth 범위 확인

Camera-frame detections arrived, but map-frame detections did not
-> map -> camera_color_optical_frame TF 확인

Map-frame detections arrived, but no confirmed trash yet
-> confirm_threshold_n, distance_threshold_m, 객체 위치 흔들림 확인

Full perception pipeline reached /confirmed_trash
-> 객체인식부터 map 좌표 확정까지 연결 완료
```

노트북에서 이 probe를 실행할 수도 있지만, 노트북 ROS 환경에 `vision_msgs`가 없으면 탐지 토픽 디코딩은 제한된다. 이 경우에도 카메라/TF/RTAB-Map 일부 상태는 확인할 수 있다.

---

## 필수 검증 명령

### 1. 카메라 입력 확인

```bash
ros2 topic list -t | grep -E 'color|depth|camera_info'
ros2 topic hz /camera/camera/color/image_raw
ros2 topic hz /camera/camera/aligned_depth_to_color/image_raw
ros2 topic echo /camera/camera/color/camera_info --once
```

기대값:

```text
/camera/camera/color/image_raw
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/color/camera_info
대략 15Hz
```

### 2. 위치추정 확인

```bash
ros2 topic echo /rtabmap/odom_info --once | grep -E 'lost|matches|inliers|features|local_map_size'
timeout 5 ros2 run tf2_ros tf2_echo map base_footprint
timeout 5 ros2 run tf2_ros tf2_echo map camera_color_optical_frame
```

기대값:

```text
lost: false
inliers가 0이 아님
map -> base_footprint TF 출력
map -> camera_color_optical_frame TF 출력
```

### 3. 객체 탐지 노드 생존 확인

```bash
ros2 topic echo /trash_detector/heartbeat --once
ros2 topic info /detected_objects -v
```

주의:

- `/detected_objects`가 안 나와도 heartbeat가 나오면 노드는 살아 있는 것이다.
- 탐지 대상이 없거나 depth가 유효하지 않으면 `/detected_objects`는 발행되지 않을 수 있다.

### 4. map 좌표 변환 확인

```bash
ros2 topic echo /detected_objects --once
ros2 topic echo /detected_objects_map --once
```

판단:

```text
/detected_objects는 frame_id=camera_color_optical_frame
/detected_objects_map은 frame_id=map
```

### 5. 확정 쓰레기 확인

```bash
ros2 topic echo /confirmed_trash --once
```

안 나오면 먼저 아래를 본다.

```bash
ros2 topic echo /detected_objects_map --once
ros2 param get /trash_aggregator distance_threshold_m
ros2 param get /trash_aggregator confirm_threshold_n
```

---

## Mock 검증

실제 YOLO 모델이나 depth가 불안정할 때 aggregator만 먼저 검증할 수 있다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID=14
export ROS_LOCALHOST_ONLY=0
export FASTDDS_BUILTIN_TRANSPORTS=UDPv4

ros2 run trashbot_perception mock_detection_publisher \
  --ros-args \
  -p detection_range_m:=1.5 \
  -p publish_rate_hz:=5.0
```

다른 터미널:

```bash
ros2 run trashbot_perception trash_aggregator \
  --ros-args \
  -p robot_short:=duri \
  -p distance_threshold_m:=0.5 \
  -p confirm_threshold_n:=3
```

확인:

```bash
ros2 topic echo /detected_objects_map --once
ros2 topic echo /confirmed_trash --once
```

주의:

- `mock_detection_publisher`는 `/odom`을 구독한다.
- 실물 RTAB-Map 주행 중에는 `/odom`이 RTAB-Map visual odometry 기준으로 살아 있어야 한다.
- 시뮬레이션 검증용 성격이 강하므로 실물 객체 위치 정확도 검증으로 쓰면 안 된다.

---

## 현재 Nav2 장애물 회피 준비 상태

현재 `nav2_duri_real.yaml` 기준:

```yaml
local_costmap:
  local_costmap:
    ros__parameters:
      robot_radius: 0.45
      plugins: ["inflation_layer"]

global_costmap:
  global_costmap:
    ros__parameters:
      robot_radius: 0.45
      plugins: ["static_layer", "inflation_layer"]
```

의미:

```text
저장된 지도 기반 이동은 가능
로봇 반경 45cm는 반영됨
실시간 depth 장애물은 아직 local_costmap에 들어가지 않음
```

실시간 장애물 회피를 하려면 아래 중 하나가 추가로 필요하다.

### 선택지 A. depthimage_to_laserscan

RGB-D depth image를 2D laser scan처럼 바꿔서 Nav2 obstacle layer에 넣는 방식이다.

필요 토픽:

```text
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/color/camera_info
-> /scan
```

장점:

- 2D 장애물 회피에 단순하다.
- Duri처럼 평면 주행 로봇에는 먼저 시도하기 좋다.

주의:

- 카메라 높이와 각도 때문에 바닥을 장애물로 오인할 수 있다.
- depth 최소/최대 거리, scan height, range 설정을 반드시 조정해야 한다.

### 선택지 B. PointCloud2 obstacle layer

depth point cloud를 costmap obstacle source로 넣는 방식이다.

필요 토픽 후보:

```text
/rtabmap/odom_local_scan_map
또는 RealSense point cloud topic
```

장점:

- 3D 구조를 더 많이 쓸 수 있다.

주의:

- Jetson 부하가 커질 수 있다.
- voxel layer 설정과 필터링이 필요하다.

현재 추천:

```text
먼저 depthimage_to_laserscan으로 /scan을 만들고,
local_costmap obstacle_layer에 /scan을 넣어 실시간 회피를 검증한다.
```

---

## 객체인식 팀이 바로 확인해야 할 것

1. 실제 모델 파일이 Jetson에서 로드되는지 확인한다.

```bash
ls -lh /path/to/model.pt /path/to/model.engine
```

2. 카메라 토픽이 YOLO 노드 입력과 맞는지 확인한다.

```bash
ros2 topic echo /camera/camera/color/image_raw --once --field header
ros2 topic echo /camera/camera/aligned_depth_to_color/image_raw --once --field header
```

3. depth와 color 해상도가 같은지 확인한다.

```bash
ros2 topic echo /camera/camera/color/image_raw --once --field height
ros2 topic echo /camera/camera/color/image_raw --once --field width
ros2 topic echo /camera/camera/aligned_depth_to_color/image_raw --once --field height
ros2 topic echo /camera/camera/aligned_depth_to_color/image_raw --once --field width
```

4. 탐지 클래스명이 aggregator 매핑과 맞는지 확인한다.

```bash
ros2 topic echo /detected_objects --once | grep -E 'class_id|score'
```

5. `/detected_objects_map`이 나오는지 확인한다.

```bash
timeout 5 ros2 run tf2_ros tf2_echo map camera_color_optical_frame
ros2 topic echo /detected_objects_map --once
```

6. `/confirmed_trash`가 나오는지 확인한다.

```bash
ros2 topic echo /confirmed_trash --once
```

---

## 흔한 문제와 원인

### `/detected_objects`가 안 나온다

가능 원인:

- YOLO 모델 파일 경로가 틀렸다.
- 탐지 confidence가 너무 높다.
- 실제 화면에 탐지 클래스가 없다.
- depth가 0이거나 `0.3m ~ 3.0m` 범위 밖이다.
- depth/color 해상도가 다르다.
- `align_depth.enable:=true`가 아니다.

확인:

```bash
ros2 topic echo /trash_detector/heartbeat --once
ros2 topic hz /camera/camera/color/image_raw
ros2 topic hz /camera/camera/aligned_depth_to_color/image_raw
```

### `/detected_objects`는 나오는데 `/detected_objects_map`이 안 나온다

가능 원인:

- `map -> camera_color_optical_frame` TF가 없다.
- RTAB-Map 위치추정이 lost 상태다.
- robot_state_publisher가 꺼져 있다.
- 카메라 frame 이름이 예상과 다르다.

확인:

```bash
ros2 topic echo /rtabmap/odom_info --once | grep -E 'lost|matches|inliers'
timeout 5 ros2 run tf2_ros tf2_echo map camera_color_optical_frame
ros2 node list | grep -E 'robot_state|rtabmap|detection_transformer'
```

### `/confirmed_trash`가 안 나온다

가능 원인:

- 같은 객체가 3번 이상 안정적으로 들어오지 않았다.
- class label이 계속 바뀐다.
- 위치가 0.5m 이상 흔들린다.
- aggregator가 기대하는 class mapping에 없는 label이다.

확인:

```bash
ros2 topic echo /detected_objects_map
ros2 param get /trash_aggregator distance_threshold_m
ros2 param get /trash_aggregator confirm_threshold_n
```

### Nav2가 장애물을 피하지 않는다

현재 원인:

```text
local_costmap에 실시간 obstacle source가 없다.
```

해결 방향:

```text
depthimage_to_laserscan 또는 PointCloud2 obstacle layer를 추가해야 한다.
```

---

## 다음 구현 순서

객체인식 팀과 자율주행 팀 사이의 다음 작업은 이 순서가 가장 안전하다.

1. Duri Nav2 localization 상태에서 camera topic과 TF를 확인한다.
2. `realsense_3d_publisher`를 실제 모델로 실행한다.
3. `/detected_objects`가 실제 쓰레기에서 나오는지 확인한다.
4. `detection_transformer`로 `/detected_objects_map`을 만든다.
5. `trash_aggregator`로 `/confirmed_trash`를 만든다.
6. `/confirmed_trash` 메시지 형식을 백엔드/API 요구사항과 맞춘다.
7. 확정 쓰레기 위치를 Nav2 goal로 보낼지, 별도 수거 behavior로 보낼지 결정한다.
8. 실시간 장애물 회피는 별도 작업으로 `/scan` 또는 point cloud obstacle source를 local costmap에 넣는다.

---

## 최종 인수인계 판단

객체인식 팀이 지금 바로 가져다 쓸 수 있는 것은 아래다.

```text
RGB-D 입력 토픽
/detected_objects 계약
/detected_objects_map 변환 구조
/confirmed_trash 중복 제거 구조
검증 명령
실패 시 원인 분리 절차
```

아직 자율주행 쪽에서 추가로 열어줘야 하는 것은 아래다.

```text
실시간 장애물 회피 costmap 입력
확정 쓰레기를 Nav2 goal로 바꾸는 노드
백엔드/API용 최종 trash message contract
encoder + IMU EKF 전환 여부
```
