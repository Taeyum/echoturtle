# Real Broker Integration Test Plan

날짜: 2026-05-17  
범위: Jetson/Laptop MQTT bridge와 실제 MQTT broker 연동 검증  
대상: AI/EM, BE, Infra 협업 테스트

## 목적

이 문서는 로컬 Docker mosquitto 테스트가 아니라 실제 MQTT broker에서 Jetson MQTT bridge가 정상 동작하는지 확인하기 위한 절차를 정리한다.

특히 BE 서버의 `command` publish 기능이 아직 구현되기 전과 구현된 후를 나누어 테스트 범위를 명확히 한다.

```text
BE 구현 전:
  실제 broker 연결, 인증, TLS, topic, Jetson publish/subscribe 경로 검증

BE 구현 후:
  BE 애플리케이션이 실제로 command를 publish하고 Jetson이 수신하는 E2E 검증
```

## 현재 구현 상태

Jetson MQTT bridge에서 구현된 방향은 다음과 같다.

| Phase | 방향 | 노드 | 검증 가능 여부 |
|---|---|---|---|
| Phase 2 | Jetson -> Broker -> BE | `trash_event_bridge` | BE가 subscribe 중이면 실제 서버 수신 확인 가능 |
| Phase 3 | Jetson -> Broker -> BE | `robot_status_publisher` | BE가 subscribe 중이면 실제 서버 수신 확인 가능 |
| Phase 4 | BE 또는 수동 publisher -> Broker -> Jetson | `server_command_bridge` | BE 구현 전에는 `mosquitto_pub`으로 대체 테스트 가능 |

BE에서 아직 서버 명령 publish가 구현되지 않았다면 아래 E2E는 불가능하다.

```text
BE application
  -> command 생성
  -> 실제 broker publish
  -> Jetson server_command_bridge 수신
```

하지만 실제 broker 기준으로 다음은 테스트할 수 있다.

```text
실제 broker 접속
TLS/auth 확인
Jetson -> broker publish 확인
broker -> Jetson subscribe 확인
topic 이름 확인
payload schema 확인
```

## 테스트 전에 BE/Infra에서 받아야 할 값

| 값 | 예시 | 설명 |
|---|---|---|
| `MQTT_HOST` | `echoturtle.kr` | 실제 MQTT broker host |
| `MQTT_PORT` | `8883` | TLS MQTT port |
| `MQTT_USE_TLS` | `true` | 실제 broker는 TLS 사용 |
| `MQTT_USERNAME` | `iot-server` | MQTT 계정 |
| `IOT_MQTT_PASSWORD` | 별도 전달 | Git에 저장 금지 |
| `ROBOT_ID` | `turtle_small_001` | 테스트 대상 로봇 id |
| `ROBOT_NAME` | `작은 거북이` | 표시용 로봇 이름 |
| `PLOGGING_ID` | `plogging_test_001` | 테스트 플로깅 id |
| 서버 subscribe topic | `eco-turtle/robots/+/status` 등 | BE가 실제로 보고 있는 topic |
| 서버 command publish topic | `eco-turtle/robots/{robot_id}/commands` | BE 구현 후 사용 |

## 공통 환경변수

실제 broker 테스트에서는 dev broker와 달리 TLS와 인증을 켠다.

아래 `export` 명령어들은 테스트할 터미널에 직접 입력한다. 이 환경변수들은 같은 터미널에서 실행하는 ROS2 노드에 전달된다.

```text
터미널에 export 입력
  -> 같은 터미널에서 ros2 run 실행
  -> 노드가 os.getenv(...)로 환경변수 읽음
```

예를 들어 `robot_status_publisher`를 실행할 터미널이라면, 그 터미널에 먼저 아래 값을 넣고 같은 터미널에서 `ros2 run`을 실행한다.

```bash
export MQTT_HOST=echoturtle.kr
export MQTT_PORT=8883
export MQTT_USE_TLS=true
export MQTT_USERNAME=iot-server
export IOT_MQTT_PASSWORD='BE_or_Infra_에서_받은_비밀번호'

export ROBOT_ID=turtle_small_001
export ROBOT_NAME="작은 거북이"
export PLOGGING_ID=plogging_test_001
```

새 터미널을 열면 위 환경변수는 자동으로 이어지지 않는다. 터미널마다 다시 `export`해야 한다.

```text
터미널 1에 export:
  터미널 1에서 실행한 노드만 해당 값을 사용

터미널 2:
  새로 export하지 않으면 값이 없음
```

값이 들어갔는지 확인할 때 비밀번호는 출력하지 않는다.

```bash
echo $MQTT_HOST
echo $MQTT_PORT
echo $MQTT_USE_TLS
echo $MQTT_USERNAME
echo $ROBOT_ID
echo $ROBOT_NAME
echo $PLOGGING_ID
```

비밀번호는 값 자체를 출력하지 말고 설정 여부만 확인한다.

```bash
test -n "$IOT_MQTT_PASSWORD" && echo "password set"
```

주의:

```text
IOT_MQTT_PASSWORD는 Git에 저장하지 않는다.
터미널 환경변수나 배포 secret으로만 주입한다.
```

테스트가 끝났거나 다른 broker로 바꾸려면 비밀번호를 지운다.

```bash
unset IOT_MQTT_PASSWORD
```

로컬 dev broker로 되돌릴 때는 dev 설정을 다시 export한다.

```bash
export MQTT_HOST=localhost
export MQTT_PORT=1883
export MQTT_USE_TLS=false
export MQTT_USERNAME=
unset IOT_MQTT_PASSWORD
```

운영/반복 테스트에서는 `.env`나 systemd 환경파일로 분리할 수 있지만, 협업 중 빠른 확인은 터미널 `export` 방식이 가장 단순하다.

환경변수를 넣은 뒤 같은 터미널에서 ROS2 workspace를 source한다.

```bash
source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
```

Jetson에서는 경로가 다르다.

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
```

## BE 구현 전 테스트

BE 서버에서 Jetson으로 command를 보내는 기능이 아직 없어도 실제 broker 연결 테스트는 가능하다.

### 1. 실제 broker 접속 확인

가장 먼저 `robot_status_publisher`로 실제 broker에 접속 가능한지 확인한다.

```bash
ros2 run trashbot_mqtt_bridge robot_status_publisher
```

정상 시작 로그 예:

```text
robot_status_publisher 시작: eco-turtle/robots/turtle_small_001/status
(state=IDLE, heartbeat=1.0s, status=5.0s, mqtt=echoturtle.kr:8883, tls=True)
```

BE/Infra 확인 요청:

```text
eco-turtle/robots/turtle_small_001/status 수신되나요?
type=heartbeat 들어오나요?
type=robot_status 들어오나요?
robot_id, robot_name, plogging_id 값이 맞나요?
```

이 테스트로 확인되는 것:

```text
MQTT_HOST / PORT 맞음
TLS 연결 가능
username/password 인증 가능
Jetson -> broker publish 가능
BE subscribe topic 확인 가능
```

`robot_status_publisher`는 같은 status topic으로 두 가지 payload type을 보낸다.

```text
topic:
  eco-turtle/robots/turtle_small_001/status

payload type:
  heartbeat
  robot_status
```

기본 주기:

```text
heartbeat:
  1초마다 publish

robot_status:
  5초마다 publish
```

단, 터미널 로그에서는 `robot_status`만 반복해서 보일 수 있다. 코드에서 `heartbeat` 로그는 `debug`, `robot_status` 로그는 `info`로 남기기 때문이다.

```text
기본 로그 레벨:
  INFO 이상 출력
  -> robot_status publish 로그는 보임
  -> heartbeat publish 로그는 안 보일 수 있음
```

heartbeat 로그까지 확인하려면 debug로 실행한다.

```bash
ros2 run trashbot_mqtt_bridge robot_status_publisher \
  --ros-args --log-level robot_status_publisher:=debug
```

BE 확인 기준은 터미널 로그가 아니라 실제 수신 payload의 `type`이다.

```text
BE에서 확인:
  type=heartbeat
  type=robot_status
```

### 2. `trash_detected` 수신 확인

`trash_event_bridge`는 `/confirmed_trash`가 들어와야 MQTT `trash_detected`를 publish한다.

테스트 방법은 두 가지다.

| 방식 | 목적 | 추천 상황 |
|---|---|---|
| A. mock `/confirmed_trash` | MQTT 이벤트 schema와 BE 수신만 빠르게 확인 | 실제 perception 없이 서버 수신만 먼저 볼 때 |
| B. Gazebo/RViz perception pipeline | 시뮬레이션 탐지부터 MQTT까지 통합 확인 | 실제 로봇 전 전체 흐름을 볼 때 |

#### A. mock `/confirmed_trash`로 빠른 확인

`trash_event_bridge`를 실행한다.

```bash
ros2 run trashbot_mqtt_bridge trash_event_bridge
```

BE 확인 topic:

```text
eco-turtle/robots/turtle_small_001/events
```

BE 확인 payload type:

```text
trash_detected
```

다른 터미널에서 mock `/confirmed_trash`를 한 번 발행한다. 이 방식은 실제 YOLO/Gazebo 없이 BE가 `trash_detected`를 받는지 확인하는 데 좋다.

```bash
ros2 topic pub --once /confirmed_trash vision_msgs/msg/Detection3DArray "
detections:
- results:
  - hypothesis:
      class_id: 'BOTTLE_CAP:trash_test_0001'
      score: 0.91
    pose:
      pose:
        position:
          x: 0.0
          y: 0.0
          z: 0.0
        orientation:
          x: 0.0
          y: 0.0
          z: 0.0
          w: 1.0
  bbox:
    center:
      position:
        x: 1.2
        y: 3.4
        z: 0.0
      orientation:
        x: 0.0
        y: 0.0
        z: 0.0
        w: 1.0
    size:
      x: 0.1
      y: 0.1
      z: 0.1
"
```

기대 결과:

```text
trash_event_bridge 로그:
  trash_detected publish: message_id=msg_... trash_id=trash_test_0001 type=BOTTLE_CAP ...

BE 수신:
  topic=eco-turtle/robots/turtle_small_001/events
  type=trash_detected
```

#### B. Gazebo/RViz perception pipeline으로 통합 확인

실제 perception pipeline까지 포함해 보려면 Gazebo/RViz 환경에서 `/confirmed_trash`가 만들어지는지 확인한 뒤 `trash_event_bridge`가 이를 실제 broker로 보내는지 본다.

이 테스트는 실제 RealSense/YOLO를 쓰는 테스트가 아니다. Gazebo에서 로봇을 띄우고, `mock_detection_publisher`가 맵 위의 가짜 쓰레기 위치를 기준으로 `/detected_objects_map`을 발행한다. `trash_aggregator`는 이를 여러 번 누적한 뒤 `/confirmed_trash`를 만들고, `trash_event_bridge`가 MQTT `trash_detected`로 변환한다.

```text
Gazebo robot movement
  -> /odom
  -> mock_detection_publisher
  -> /detected_objects_map
  -> trash_aggregator
  -> /confirmed_trash
  -> trash_event_bridge
  -> MQTT trash_detected
```

현재 mock 쓰레기 위치:

| class | map 위치 | 설명 |
|---|---:|---|
| `bottle_cap` | `(2.0, 0.0, 0.0)` | API `BOTTLE_CAP`, `SUCTION` |
| `can` | `(0.0, 2.0, 0.0)` | API `CAN`, `PUSH` |
| `plastic_bottle` | `(-2.0, -2.0, 0.0)` | API `PLASTIC_BOTTLE`, `PUSH` |

기본 탐지 반경은 `1.0m`이다. 로봇이 위 위치 근처로 이동해야 `/detected_objects_map`이 발행된다. RViz에는 `/fake_trash_ground_truth`가 노란색 마커로 표시되고, 실제 mock detection은 `/detection_markers`로 표시된다.

##### B-1. 처음 한 번 빌드

launch, RViz config, perception node 수정이 install space에 반영되어 있어야 한다. 처음 실행하거나 파일을 수정한 뒤에는 먼저 빌드한다.

노트북:

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws

source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_perception trashbot_mqtt_bridge
source install/setup.bash
```

Jetson:

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws

source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_perception trashbot_mqtt_bridge
source install/setup.bash
```

빌드 성공 기준:

```text
Finished <<< trashbot_perception
Finished <<< trashbot_mqtt_bridge
Summary: 2 packages finished
```

##### B-2. 실행 순서 요약

`/confirmed_trash`는 확정 순간에 1회만 발행되는 이벤트성 topic이다. 따라서 `trash_event_bridge`를 나중에 켜면 이미 지나간 `/confirmed_trash`를 놓칠 수 있다.

권장 실행 순서는 다음과 같다.

```text
1. 시뮬레이션 실행
   Gazebo/RViz + mock_detection_publisher + trash_aggregator

2. MQTT bridge 실행
   trash_event_bridge를 먼저 켜서 /confirmed_trash를 기다리게 함

3. 확인용 echo 실행
   /confirmed_trash를 눈으로 보고 싶을 때만 별도 터미널에서 켬

4. 로봇 이동
   RViz의 GT 마커 근처로 이동해서 detection 발생

5. 로그 확인
   trash_aggregator [CONFIRMED]
   /confirmed_trash echo
   trash_event_bridge trash_detected publish

6. BE/Infra 수신 확인
   서버가 실제로 type=trash_detected를 받았는지 확인
```

중요:

```text
trash_event_bridge의 publish 로그:
  Jetson이 실제 broker로 MQTT publish를 호출했고 broker가 publish id를 반환했다는 뜻

BE 서버 수신 완료:
  BE/Infra 로그에서 topic과 payload를 확인해야 최종 확정
```

즉 `trash_detected publish: message_id=... mid=1` 로그는 Jetson 쪽 발행 성공 신호지만, 서버 DB 적재나 BE subscribe 처리는 BE/Infra 확인이 필요하다.

##### B-3. 터미널 1: 시뮬레이션 환경 실행

새 터미널에서 ROS2 workspace를 source한 뒤 launch를 실행한다.

노트북:

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws

source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_perception phase6_sim_env.launch.py
```

Jetson:

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws

source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_perception phase6_sim_env.launch.py
```

Jetson에 SSH로 접속해서 GUI를 띄우는 경우에는 `ssh -X` 또는 `ssh -Y`가 필요할 수 있다. 노트북 로컬에서 실행하면 Gazebo/RViz 창이 바로 뜬다.

RViz 없이 Gazebo와 노드만 실행하고 싶으면:

```bash
ros2 launch trashbot_perception phase6_sim_env.launch.py use_rviz:=false
```

이 launch에는 다음 노드가 포함된다.

```text
Gazebo Mari spawn
RViz marker view
map -> odom static TF
joint_state_publisher
trash_aggregator
mock_detection_publisher
detection_visualizer
```

##### B-4. 터미널 2: MQTT bridge 먼저 실행

시뮬레이션이 올라온 뒤, 로봇을 움직이기 전에 `trash_event_bridge`를 먼저 실행한다. 이 터미널에는 실제 broker 환경변수와 ROS2 source가 모두 필요하다.

노트북:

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
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge trash_event_bridge
```

Jetson:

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

대기 로그:

```text
trash_event_bridge 시작: /confirmed_trash -> eco-turtle/robots/turtle_small_001/events
(robot_id=turtle_small_001, plogging_id=plogging_test_001, mqtt=echoturtle.kr:8883, tls=True)
```

이 로그가 보이면 bridge가 `/confirmed_trash`를 기다리는 상태다. 아직 `trash_detected publish` 로그가 없어도 정상이다.

##### B-5. 터미널 3: ROS2 topic과 RViz 확인

확인용 터미널을 하나 더 열고 ROS2 workspace를 source한다.

노트북:

```bash
source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
```

Jetson:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
```

topic 목록 확인:

```bash
ros2 topic list | grep -E 'detected|confirmed|marker|trash|points|camera'
```

기대 topic 예:

```text
/camera/camera/aligned_depth_to_color/camera_info
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/color/camera_info
/camera/camera/color/image_raw
/camera/camera/depth/color/points
/confirmed_trash
/detected_objects_map
/detection_markers
/fake_trash_ground_truth
```

위 목록이 모두 보이면 Gazebo RGB-D camera, mock detection, detection marker, fake trash ground truth, aggregator output topic이 모두 올라온 상태다.

RViz에서 보이는 요소는 다음처럼 해석한다.

```text
GT: bottle_cap / can / plastic_bottle
  -> /fake_trash_ground_truth
  -> mock 쓰레기의 고정 위치

bottle_cap 0.85 같은 라벨
  -> /detection_markers
  -> 로봇이 감지 반경 안에 들어와 실제 mock detection이 발행된 상태

Camera PointCloud2
  -> /camera/camera/depth/color/points
  -> Gazebo RGB-D camera point cloud
```

Gazebo 화면에는 실제 쓰레기 모델이 보이지 않는다. 이 테스트의 쓰레기는 Gazebo object가 아니라 ROS marker이므로 RViz에서 위치를 확인한다.

PointCloud2가 보이지 않으면 먼저 topic이 발행 중인지 확인한다.

```bash
ros2 topic list | grep points
ros2 topic hz /camera/camera/depth/color/points
```

`/camera/camera/depth/color/points`가 없으면 Gazebo camera plugin이 아직 올라오지 않았거나, 시뮬레이션 launch가 camera topic을 내지 않는 상태다. topic은 있는데 RViz에 안 보이면 RViz Fixed Frame이 `map`인지, TF에서 `map -> odom -> base_footprint -> camera_color_optical_frame` 경로가 이어지는지 확인한다.

##### B-6. 터미널 3 선택: `/confirmed_trash` echo 켜두기

`/confirmed_trash`를 직접 보고 싶으면 로봇을 움직이기 전에 echo를 먼저 켜둔다.

```bash
ros2 topic echo /confirmed_trash
```

이 echo는 필수는 아니다. MQTT 전송 확인만 목적이면 `trash_event_bridge` 로그와 BE/Infra 수신 확인으로 충분하다.

##### B-7. 터미널 4: 로봇 이동

다른 터미널에서 keyboard teleop을 실행한다.

노트북:

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws

source /opt/ros/humble/setup.bash
source install/setup.bash

python3 src/trashbot_description/scripts/teleop_mari_keyboard.py
```

Jetson:

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws

source /opt/ros/humble/setup.bash
source install/setup.bash

python3 src/trashbot_description/scripts/teleop_mari_keyboard.py
```

로봇을 RViz의 노란색 `GT` 마커 근처로 이동시킨다. 기본 탐지 반경이 `1.0m`이므로 정확히 마커 위에 올리지 않아도 근처에 들어가면 mock detection이 발행된다.

키보드 조작이 어렵거나 빠르게 smoke test만 하고 싶으면, 임시로 `/cmd_vel`을 직접 발행할 수 있다.

```bash
ros2 topic pub --rate 10 /cmd_vel geometry_msgs/msg/Twist \
  "{linear: {x: 0.2, y: 0.0, z: 0.0}, angular: {x: 0.0, y: 0.0, z: 0.0}}"
```

정지:

```bash
ros2 topic pub --once /cmd_vel geometry_msgs/msg/Twist \
  "{linear: {x: 0.0, y: 0.0, z: 0.0}, angular: {x: 0.0, y: 0.0, z: 0.0}}"
```

##### B-8. 성공 기준

아래 세 가지가 함께 보이면 Gazebo/RViz mock perception에서 MQTT publish까지 성공한 것이다.

1. `trash_aggregator`가 확정 쓰레기를 만든다.

```text
[trash_aggregator-6] [INFO] [1779010628.587843616] [trash_aggregator]:
[CONFIRMED] trash_20260517_duri_000001 (BOTTLE_CAP) @ (2.00, 0.00, 0.00)
```

2. 선택적으로 `/confirmed_trash` echo에서 같은 객체를 확인한다.

```text
header:
  frame_id: map
detections:
- results:
  - hypothesis:
      class_id: BOTTLE_CAP:trash_20260517_duri_000001
      score: 0.85
  bbox:
    center:
      position:
        x: 2.0
        y: 0.0
        z: 0.0
```

3. `trash_event_bridge`가 MQTT publish를 수행한다.

```text
[INFO] [1779010599.133802566] [trash_event_bridge]:
trash_event_bridge 시작: /confirmed_trash -> eco-turtle/robots/turtle_small_001/events
(robot_id=turtle_small_001, plogging_id=plogging_test_001, mqtt=echoturtle.kr:8883, tls=True)

[INFO] [1779010628.590240028] [trash_event_bridge]:
trash_detected publish: message_id=msg_20260517_ab12cd trash_id=trash_20260517_duri_000001 type=BOTTLE_CAP conf=0.850 mid=1
```

이 로그가 보이면 아래 흐름이 성공한 것이다.

```text
mock_detection_publisher
  -> /detected_objects_map
  -> trash_aggregator
  -> /confirmed_trash
  -> trash_event_bridge
  -> MQTT trash_detected publish
```

최종 BE 수신 확인은 BE/Infra 로그로 확인한다.

```text
topic:
  eco-turtle/robots/turtle_small_001/events

payload:
  message_id=msg_20260517_ab12cd
  type=trash_detected
  data.trash_id=trash_20260517_duri_000001
  data.trash_type=BOTTLE_CAP
  data.confidence=0.85
  data.position={x:2.0, y:0.0, z:0.0}
```

##### B-9. 참고 및 트러블슈팅

`/confirmed_trash` echo가 비어 있는데 `trash_aggregator`에는 `[CONFIRMED]`가 찍혔다면 대부분 정상이다. `/confirmed_trash`는 계속 남아 있는 상태 topic이 아니라 확정 순간에 1회 발행되는 이벤트성 topic이기 때문이다.

```text
CONFIRMED 순간:
  trash_aggregator가 /confirmed_trash 1회 publish

echo나 bridge를 나중에 실행:
  이미 지나간 메시지는 못 봄
```

따라서 `ros2 topic echo /confirmed_trash` 또는 `trash_event_bridge`는 로봇을 움직이기 전에 먼저 켜둔다.

RViz에서 아래 경고가 나올 수 있다.

```text
Message Filter dropping message: frame 'camera_color_optical_frame'
for reason 'discarding message because the queue is full'
```

이는 PointCloud2 메시지가 많아서 RViz가 화면에 모두 그리지 못할 때 흔히 보이는 경고다. `/confirmed_trash` 발행이나 MQTT publish와 직접적인 관련은 없다.

테스트 중 불편하면 아래 중 하나로 처리한다.

```text
1. RViz에서 Camera PointCloud2 display를 잠시 끈다.
2. PointCloud2 display의 Queue Size를 키운다.
3. MQTT 통합 검증만 할 때는 RViz를 use_rviz:=false로 끈다.
```

`trash_event_bridge` 로그에는 `message_id`와 `mid`가 함께 나온다. 두 값의 의미는 다르다.

```text
mid:
  MQTT publish call에 대한 client 내부 id

message_id:
  MQTT payload envelope 안에 들어가는 서버 추적용 id
```

BE/Infra 확인을 요청할 때는 `message_id`를 우선 전달한다. `trash_id`, `trash_type`, topic도 함께 전달하면 더 찾기 쉽다.

예:

```text
Gazebo/RViz mock perception pipeline으로 trash_detected 발행했습니다.
topic=eco-turtle/robots/turtle_small_001/events
message_id=msg_20260517_ab12cd
trash_id=trash_20260517_duri_000001
trash_type=BOTTLE_CAP
confidence=0.85
position=(2.0, 0.0, 0.0)
type=trash_detected 수신됐는지 확인 부탁드립니다.
```

## 실제 RealSense/YOLO pipeline 연동 확인

실제 RealSense/YOLO pipeline으로 확인할 때는 Gazebo mock이 아니라 실제 카메라 topic, YOLO TensorRT engine, `/confirmed_trash`, MQTT `trash_detected`까지 이어서 확인한다.

실제 하드웨어 흐름:

```text
RealSense
  -> realsense_3d_publisher
  -> /detected_objects
  -> detection_transformer
  -> /detected_objects_map
  -> trash_aggregator
  -> /confirmed_trash
  -> trash_event_bridge
  -> MQTT trash_detected
```

`ai_pipeline.launch.py`는 `/confirmed_trash`를 만드는 perception pipeline이고, `trash_event_bridge`는 `/confirmed_trash`를 실제 broker로 보내는 MQTT bridge다. 따라서 둘 다 필요하다.

### 터미널 1: RealSense camera 실행

`ai_pipeline.launch.py`는 RealSense driver를 직접 실행하지 않는다. 먼저 카메라 topic을 올린다.

Jetson:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch realsense2_camera rs_launch.py \
  align_depth.enable:=true \
  rgb_camera.color_profile:=1280x720x30 \
  depth_module.depth_profile:=848x480x30
```

노트북:

```bash
source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch realsense2_camera rs_launch.py \
  align_depth.enable:=true \
  rgb_camera.color_profile:=1280x720x30 \
  depth_module.depth_profile:=848x480x30
```

필수 topic 확인:

```bash
ros2 topic list | grep -E 'camera|color|depth|points'
```

기대 topic:

```text
/camera/camera/color/image_raw
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/color/camera_info
```

### 터미널 2: AI perception pipeline 실행

Jetson:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch trashbot_perception ai_pipeline.launch.py
```

노트북:

```bash
source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/ssafy/turtle/S14P31C205/ai/models/trained/best.pt \
  imgsz:=1024 \
  conf:=0.15
```

Jetson 기본값:

```text
model=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine
imgsz=1024
conf=0.15
no_display=false
display_every_n=5
```

화면을 끄고 실제 자율주행에 가깝게 확인하려면:

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  no_display:=true
```

화면은 보고 싶지만 너무 느리면:

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  no_display:=false \
  display_every_n:=10
```

`display_every_n`은 화면 갱신만 줄인다. YOLO 추론과 ROS2 publish는 매 프레임 수행한다.

### 터미널 3: MQTT trash event bridge 실행

`trash_event_bridge`는 `/confirmed_trash`를 구독하는 이벤트 bridge다. `/confirmed_trash`는 확정 순간에 1회만 발행되므로, 로봇을 움직여 쓰레기가 확정되기 전에 미리 켜둔다.

Jetson:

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

정상 시작 로그:

```text
trash_event_bridge 시작: /confirmed_trash -> eco-turtle/robots/turtle_small_001/events
```

### 터미널 4: 확인용 topic echo

필수는 아니지만 디버깅할 때 켜두면 좋다.

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic echo /confirmed_trash
```

노트북이면 source 경로만 노트북 경로로 바꾼다.

### 성공 기준

`/confirmed_trash` 기대 예:

```text
header:
  frame_id: map
detections:
- results:
  - hypothesis:
      class_id: BOTTLE_CAP:trash_20260517_duri_000001
      score: 0.85
  bbox:
    center:
      position:
        x: 2.0
        y: 0.0
        z: 0.0
```

`trash_event_bridge` 기대 로그:

```text
trash_detected publish: message_id=msg_... trash_id=trash_20260517_duri_000001 type=BOTTLE_CAP conf=0.850 mid=1
```

이 로그가 나오면 Jetson MQTT client가 실제 broker로 publish를 수행한 것이다. 서버가 최종 수신했는지는 BE/Infra에서 `message_id` 기준으로 확인한다.

BE/Infra 확인 요청 예:

```text
실제 RealSense/YOLO pipeline으로 trash_detected 발행했습니다.
topic=eco-turtle/robots/turtle_small_001/events
message_id=msg_...
trash_id=trash_20260517_duri_000001
trash_type=BOTTLE_CAP
confidence=0.85
position=(x, y, z)
수신됐는지 확인 부탁드립니다.
```

### VSLAM과 함께 사용할 때

담배꽁초 탐지는 1024 입력이 필요하지만, VSLAM/RTAB-Map은 480 계열 입력을 선호한다. 따라서 최종 구조는 한 RealSense driver에서 원본을 받고, 앞단 resize/relay node가 목적별 topic으로 나누는 방향이 좋다.

```text
RealSense 원본 RGB-D
  -> VSLAM용 resize stream
  -> Detection용 high-res stream
```

`realsense_3d_publisher`는 아래 topic argument를 받을 수 있다.

```text
color_topic
depth_topic
camera_info_topic
```

resize node가 들어오면 `ai_pipeline.launch.py` 실행 시 topic만 바꿔서 연결한다.

```bash
ros2 launch trashbot_perception ai_pipeline.launch.py \
  color_topic:=/camera/detection/color/image_raw \
  depth_topic:=/camera/detection/aligned_depth_to_color/image_raw \
  camera_info_topic:=/camera/detection/color/camera_info
```

### 3. BE command 구현 전 Phase 4 수신 테스트

BE 애플리케이션이 아직 command를 publish하지 못한다면 `mosquitto_pub`으로 BE 역할을 대신한다.

터미널 1: `server_command_bridge` 실행

```bash
ros2 run trashbot_mqtt_bridge server_command_bridge
```

터미널 2: ROS2 `/commands` 확인

```bash
ros2 topic echo /commands std_msgs/msg/String
```

터미널 3: 실제 broker에 command 수동 publish

```bash
mosquitto_pub \
  -h echoturtle.kr \
  -p 8883 \
  --tls-version tlsv1.2 \
  -u iot-server \
  -P 'BE_or_Infra_에서_받은_비밀번호' \
  -t 'eco-turtle/robots/turtle_small_001/commands' \
  -m '{"message_id":"msg_test_001","type":"command","command_id":"cmd_test_001","timestamp":"2026-05-17T10:30:05+09:00","data":{"action":"START_PATROL"}}'
```

Jetson/Laptop 기대 결과:

```text
server_command_bridge 로그:
  server command 수신: message_id=msg_test_001 command_id=cmd_test_001 action=START_PATROL -> /commands

ros2 topic echo /commands:
  data: '{"message_id":"msg_test_001","type":"command",...}'
```

이 테스트로 확인되는 것:

```text
실제 broker의 commands topic subscribe 가능
TLS/auth가 subscribe 방향에서도 동작
topic 이름이 Jetson과 broker 기준으로 맞음
server_command_bridge가 MQTT payload를 ROS2 /commands로 전달
```

이 테스트로 확인되지 않는 것:

```text
BE 애플리케이션이 command를 생성하고 publish하는 로직
BE의 command trigger 조건
BE의 command_id 생성 규칙
```

## BE 구현 후 테스트

BE에서 command publish 기능이 구현되면 실제 E2E를 확인한다.

E2E는 `End-to-End`의 줄임말이다. 시스템의 한쪽 끝에서 시작한 요청이 중간 구성요소를 모두 지나 반대쪽 끝까지 도착하는지 확인하는 테스트를 뜻한다.

이 문서에서 command E2E는 아래 전체 흐름을 말한다.

```text
BE application
  -> 실제 MQTT broker
  -> server_command_bridge
  -> ROS2 /commands
  -> 로봇 제어 노드
  -> command_result
  -> 실제 MQTT broker
  -> BE application
```

현재 Phase 4에서 검증한 범위는 이 중 앞쪽 절반이다.

```text
BE application
  -> 실제 MQTT broker
  -> server_command_bridge
  -> ROS2 /commands
```

아직 `command_result` 회신과 실제 로봇 동작 dispatch는 후속 phase에서 구현한다.

### 1. BE -> Jetson command E2E

터미널 1: `server_command_bridge` 실행

```bash
ros2 run trashbot_mqtt_bridge server_command_bridge
```

터미널 2: ROS2 `/commands` 확인

```bash
ros2 topic echo /commands std_msgs/msg/String
```

BE가 publish할 topic:

```text
eco-turtle/robots/turtle_small_001/commands
```

BE가 보낼 payload:

```json
{
  "message_id": "msg_test_001",
  "type": "command",
  "command_id": "cmd_test_001",
  "timestamp": "2026-05-17T10:30:05+09:00",
  "data": {
    "action": "START_PATROL"
  }
}
```

Jetson 기대 결과:

```text
server_command_bridge 로그:
  server command 수신: message_id=msg_test_001 command_id=cmd_test_001 action=START_PATROL -> /commands

/commands:
  type=command JSON 수신
```

이 테스트로 확인되는 것:

```text
BE 애플리케이션 command publish 동작
BE와 Jetson의 robot_id/topic 일치
BE payload schema 일치
Jetson MQTT subscribe 수신
ROS2 /commands publish
```

### 1-1. 실제 테스트 결과: 서버 command 수신 성공

날짜: 2026-05-18  
방향: BE -> 실제 broker -> Jetson/Laptop MQTT bridge -> ROS2 `/commands`

목적:

```text
BE가 실제 broker에 command를 publish했을 때
server_command_bridge가 이를 수신하고
ROS2 /commands topic으로 전달하는지 확인
```

실행 노드:

```bash
ros2 run trashbot_mqtt_bridge server_command_bridge
```

구독 MQTT topic:

```text
eco-turtle/robots/turtle_small_001/commands
```

출력 ROS2 topic:

```text
/commands
```

확인용 echo:

```bash
ros2 topic echo /commands std_msgs/msg/String
```

성공 기준:

```text
server_command_bridge 로그:
  server command 수신: message_id=... command_id=... action=START_PATROL -> /commands

ros2 topic echo /commands:
  data: '{"message_id":"...","type":"command",...}'
```

테스트 결과:

```text
PASS
서버가 실제 broker로 publish한 command를 server_command_bridge가 수신했고,
ROS2 /commands echo에서 command JSON을 확인했다.
```

현재 Phase 4 구현 범위:

```text
구현됨:
  MQTT commands topic subscribe
  type=command payload 파싱
  ROS2 /commands publish

아직 미구현:
  manual-control topic subscribe
  command_result 자동 회신
  command action을 실제 자율주행/정지/수동제어 로직에 dispatch
```

따라서 이번 성공은 "서버 command downlink 수신 경로" 검증이다. BE가 `command_result`까지 기다리는 완전한 E2E 검증은 후속 phase에서 command_result 회신 로직을 붙인 뒤 다시 확인한다.

### 1-2. 서버 command 수신 테스트 재현 절차

이 테스트는 서버가 로봇에게 명령을 보내는 downlink 테스트다.

현재 구현과 매칭하면 아래 흐름이다.

```text
BE
  -> MQTT eco-turtle/robots/{robot_id}/commands
  -> server_command_bridge
  -> ROS2 /commands
```

즉 이 테스트에서 실행해야 하는 노드는 `trash_event_bridge`가 아니라 `server_command_bridge`다.

`trash_event_bridge`는 반대 방향이다.

```text
/confirmed_trash
  -> trash_event_bridge
  -> MQTT trash_detected
  -> BE
```

#### 현재 코드로 가능한 테스트

```text
서버가 command를 MQTT로 publish
  -> Jetson/Laptop의 server_command_bridge가 수신
  -> ROS2 /commands로 publish
  -> ros2 topic echo /commands에서 확인
```

#### 아직 현재 코드에 없는 부분

```text
manual-control subscribe
command_result 자동 회신
실제 로봇 동작 dispatch
```

v2 핸드오프 11단계 기준으로는 `command_result` 회신이 의무다. 하지만 현재 Phase 4는 아직 "수신해서 `/commands`로 넘기는 bridge"까지만 구현되어 있다. 따라서 서버가 `command_result`까지 기다리는 테스트라면 timeout이 날 수 있다.

현재 완료 기준은 다음이다.

```text
Jetson/Laptop이 서버 command를 실제 broker에서 받는다.
받은 command를 ROS2 /commands로 넘긴다.
```

#### 터미널 1: `server_command_bridge` 실행

노트북에서 실행:

```bash
export MQTT_HOST=echoturtle.kr
export MQTT_PORT=8883
export MQTT_USE_TLS=true
export MQTT_USERNAME=iot-server
export IOT_MQTT_PASSWORD='받은_비밀번호'

export ROBOT_ID=turtle_small_001

source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge server_command_bridge
```

Jetson에서 실행:

```bash
export MQTT_HOST=echoturtle.kr
export MQTT_PORT=8883
export MQTT_USE_TLS=true
export MQTT_USERNAME=iot-server
export IOT_MQTT_PASSWORD='받은_비밀번호'

export ROBOT_ID=turtle_small_001

source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge server_command_bridge
```

기대 시작 로그:

```text
server_command_bridge 시작: eco-turtle/robots/turtle_small_001/commands -> /commands
(robot_id=turtle_small_001, mqtt=echoturtle.kr:8883, tls=True)
```

이 로그가 보이면 실제 broker의 아래 topic을 subscribe하고 기다리는 상태다.

```text
eco-turtle/robots/turtle_small_001/commands
```

#### 터미널 2: ROS2 `/commands` 확인

노트북에서 실행:

```bash
source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic echo /commands std_msgs/msg/String
```

Jetson에서 실행:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic echo /commands std_msgs/msg/String
```

처음에는 아래처럼 보일 수 있다.

```text
WARNING: topic [/commands] does not appear to be published yet
```

아직 서버 command가 들어오기 전이면 정상이다. `server_command_bridge`가 실제 command를 받으면 `/commands` topic이 publish된다.

#### BE/Infra 팀원에게 요청할 내용

```text
robot_id=turtle_small_001 대상으로 command 한 번 publish 해주세요.

topic:
  eco-turtle/robots/turtle_small_001/commands

payload:
  type=command
  data.action=START_PATROL
```

예시 payload:

```json
{
  "message_id": "msg_20260518_test001",
  "type": "command",
  "robot_id": "turtle_small_001",
  "robot_name": "작은 거북이",
  "timestamp": "2026-05-18T10:30:05+09:00",
  "command_id": "cmd_20260518_test001",
  "data": {
    "action": "START_PATROL"
  }
}
```

#### 기대 결과

`server_command_bridge` 터미널:

```text
server command 수신: message_id=msg_20260518_test001 command_id=cmd_20260518_test001 action=START_PATROL -> /commands
```

`ros2 topic echo /commands` 터미널:

```text
data: '{"message_id":"msg_20260518_test001","type":"command","robot_id":"turtle_small_001","robot_name":"작은 거북이","timestamp":"2026-05-18T10:30:05+09:00","command_id":"cmd_20260518_test001","data":{"action":"START_PATROL"}}'
---
```

이 두 로그가 보이면 서버 command downlink 수신 테스트는 성공이다.

#### 주의 사항

서버가 `manual-control` topic으로 보내면 현재 bridge는 받지 못한다.

현재 subscribe 중인 topic:

```text
eco-turtle/robots/{robot_id}/commands
```

아직 subscribe하지 않는 topic:

```text
eco-turtle/robots/{robot_id}/manual-control
```

따라서 이번 테스트는 반드시 아래 topic으로 요청한다.

```text
eco-turtle/robots/turtle_small_001/commands
```

### 2. Jetson -> BE status/events 동시 확인

BE command E2E와 함께 Jetson이 서버로 보내는 status/events도 동시에 확인한다.

상태 보고:

```bash
ros2 run trashbot_mqtt_bridge robot_status_publisher
```

탐지 이벤트:

```bash
ros2 run trashbot_mqtt_bridge trash_event_bridge
```

BE 확인:

```text
eco-turtle/robots/turtle_small_001/status
  type=heartbeat
  type=robot_status

eco-turtle/robots/turtle_small_001/events
  type=trash_detected
```

## 테스트 결과 기록 양식

| 항목 | 결과 | 비고 |
|---|---|---|
| 실제 broker TCP/TLS 연결 | pass/fail | host, port |
| MQTT 인증 | pass/fail | username만 기록, password 기록 금지 |
| `heartbeat` 수신 | pass/fail | BE 로그 확인 |
| `robot_status` 수신 | pass/fail | BE 로그 확인 |
| `trash_detected` 수신 | pass/fail | mock/real 구분 |
| 수동 `command` publish 수신 | pass/fail | BE 구현 전 테스트 |
| BE 앱 `command` publish 수신 | pass/fail | BE 구현 후 테스트 |
| `/commands` ROS2 echo 확인 | pass/fail | `std_msgs/msg/String` |

## Phase 5로 넘어가기 전 기준

Phase 5로 넘어가기 전에 최소한 아래는 확인하는 것이 좋다.

```text
1. 실제 broker에 TLS/auth로 접속 가능
2. Jetson -> broker -> BE 방향 status 수신 확인
3. Jetson -> broker -> BE 방향 events 수신 확인
4. broker -> Jetson 방향 command 수동 publish 수신 확인
```

BE 구현 후에는 아래까지 확인한다.

```text
5. BE application -> broker -> Jetson command E2E 확인
```

이후 Phase 5에서는 command를 실제 로봇 동작과 연결하고, 수행 결과를 `command_result`로 서버에 보고하는 방향으로 확장한다.
