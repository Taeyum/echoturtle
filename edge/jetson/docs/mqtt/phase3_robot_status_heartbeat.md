# Phase 3: Robot Status and Heartbeat

날짜: 2026-05-16  
범위: Jetson ROS2 workspace  
패키지: `trashbot_mqtt_bridge`

## 목표

Phase 3의 목표는 Jetson이 백엔드에 로봇 생존 여부와 현재 상태를 주기적으로 보고하는 MQTT publisher 노드를 구현하는 것이다.

```text
robot_status_publisher
  -> eco-turtle/robots/{robot_id}/status
  -> {"type": "heartbeat", ...}
  -> {"type": "robot_status", ...}
```

Phase 2의 `trash_event_bridge`는 쓰레기가 확정되었을 때만 이벤트를 보낸다. 따라서 백엔드는 이벤트가 없는 시간 동안 로봇이 정상 동작 중인지, 네트워크가 끊겼는지, 대기 중인지 알 수 없다.

Phase 3에서는 별도 status publisher를 두어 백엔드가 다음을 판단할 수 있게 한다.

- 로봇이 온라인인지
- 마지막으로 통신한 시간이 언제인지
- 현재 대표 상태가 무엇인지
- 플로깅 세션에 참여 중인지
- 나중에 배터리, 위치, 주행 상태를 붙일 수 있는 기본 구조가 있는지

## 참고 API 계약

기준 문서:

```text
edge/jetson/ai/docs/api/messages/message_schema.md
edge/jetson/ai/docs/api/states/robot_state.md
edge/jetson/ai/docs/api/transport/mqtt_topics.md
```

관련 MQTT topic:

```text
eco-turtle/robots/{robot_id}/status
```

관련 payload type:

| type | 방향 | 용도 |
|---|---|---|
| `heartbeat` | 로봇 -> 서버 | 로봇 생존 여부와 연결 상태 보고 |
| `robot_status` | 로봇 -> 서버 | 로봇 위치, 자세, 배터리, 현재 상태 보고 |

## 왜 heartbeat와 robot_status를 나누는가?

`heartbeat`는 "로봇 프로세스가 살아 있고 MQTT publish가 가능하다"는 최소 신호다.

```text
로봇 살아 있음?
마지막 통신 시각은?
MQTT 연결은 유지 중?
```

`robot_status`는 로봇의 현재 상태 snapshot이다.

```text
지금 대기 중인가?
배회 중인가?
수동조종 중인가?
청소 동작 중인가?
현재 위치와 방향은?
배터리는?
```

초기 구현에서는 두 메시지를 같은 MQTT topic으로 보낸다. 수신자는 payload의 `type`으로 구분한다.

```text
topic:
  eco-turtle/robots/turtle_small_001/status

payload type:
  heartbeat
  robot_status
```

## 초기 구현 범위

처음부터 navigation, battery, localization topic을 모두 붙이지 않는다. Phase 3의 1차 목표는 백엔드가 로봇 온라인 여부를 볼 수 있는 최소 동작을 만드는 것이다.

초기 구현에 포함:

- `robot_status_publisher.py` 노드 추가
- MQTT broker 연결
- `heartbeat` 주기 publish
- `robot_status` 주기 publish
- `robot_id`, `robot_name`, `plogging_id` 환경변수/ROS parameter 적용
- 상태 기본값 관리
- dev broker에서 status topic 수신 확인

초기 구현에서 보류:

- 실제 battery topic 연동
- 실제 localization pose 연동
- navigation 상태 subscribe
- command 처리와 상태 전이
- retained message 적용
- 오류 보고 `error_report` 연동

## 구현 파일

예상 파일:

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/robot_status_publisher.py
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/launch/robot_status_publisher.launch.py
```

`setup.py`에는 console script를 등록한다.

```python
'robot_status_publisher = trashbot_mqtt_bridge.robot_status_publisher:main'
```

## 노드 역할

`robot_status_publisher` 노드는 다음 일을 한다.

1. MQTT broker에 연결한다.
2. 일정 주기로 `heartbeat`를 publish한다.
3. 일정 주기로 `robot_status`를 publish한다.
4. 현재 로봇 상태를 기본값으로 유지한다.
5. 나중에 ROS2 topic을 subscribe해서 상태, 위치, 배터리를 갱신할 수 있게 구조를 둔다.

## 환경변수와 ROS 파라미터

Phase 2와 동일하게 로봇 식별값은 ROS parameter를 우선 사용하고, 기본값은 환경변수에서 읽는다.

| 값 | ROS parameter | 환경변수 | 기본값 |
|---|---|---|---|
| 로봇 id | `robot_id` | `ROBOT_ID` | `turtle_small_001` |
| 로봇 이름 | `robot_name` | `ROBOT_NAME` | `작은 거북이` |
| 플로깅 id | `plogging_id` | `PLOGGING_ID` | `plogging_dev_001` |
| 초기 상태 | `initial_state` | `ROBOT_INITIAL_STATE` | `IDLE` |
| heartbeat 주기 | `heartbeat_interval_sec` | `HEARTBEAT_INTERVAL_SEC` | `1.0` |
| status 주기 | `status_interval_sec` | `ROBOT_STATUS_INTERVAL_SEC` | `5.0` |

MQTT 연결 설정은 Phase 1의 `MqttSettings.from_env()`를 사용한다.

| 환경변수 | dev 예시 | prod 기본값 |
|---|---|---|
| `MQTT_HOST` | `localhost` 또는 노트북 IP | `echoturtle.kr` |
| `MQTT_PORT` | `1883` | `8883` |
| `MQTT_USE_TLS` | `false` | `true` |
| `MQTT_USERNAME` | 비워도 됨 | `iot-server` |
| `IOT_MQTT_PASSWORD` | 없음 | 운영 비밀번호 |

## 로봇 상태 기본값

초기 구현에서는 `ROBOT_INITIAL_STATE` 환경변수 또는 `initial_state` ROS parameter로 시작 상태를 받는다. 값이 없으면 `IDLE`을 기본 상태로 사용한다.

```text
기본값:
  IDLE
```

`robot_status_publisher.py`는 잘못된 상태값이 백엔드로 나가지 않도록 허용 상태 목록을 가지고 있다.

```python
ROBOT_STATES = {
    "INITIALIZING",
    "IDLE",
    "PATROLLING",
    "MANUAL_CONTROL",
    "RETURNING_TO_POINT",
    "RETURNING_TO_START",
    "PUSH_APPROACHING",
    "PUSH_EXECUTING",
    "PUSH_VERIFYING",
    "SUCTION_APPROACHING",
    "SUCTION_EXECUTING",
    "SUCTION_VERIFYING",
    "EXPRESSING",
    "ENDED",
    "ERROR",
    "EMERGENCY_STOPPED",
}
```

허용 상태는 `robot_state.md`의 상태 계약을 따른다.

| 상태 | 코드값 | 설명 |
|---|---|---|
| 초기화 | `INITIALIZING` | 부팅, 센서 초기화, 서버 연결 준비 |
| 대기 | `IDLE` | 명령을 기다리는 상태 |
| 배회 | `PATROLLING` | 지정 구역을 자율 주행하며 탐색 |
| 수동조종 | `MANUAL_CONTROL` | 관리자가 직접 조작 중 |
| 지점 복귀 | `RETURNING_TO_POINT` | 청소나 수동조작 후 지정 지점으로 복귀 |
| 시작 위치 복귀 | `RETURNING_TO_START` | 종료 명령 후 시작 위치로 복귀 |
| 밀기 대상 접근 | `PUSH_APPROACHING` | 밀기 대상 쓰레기로 접근 |
| 밀기 처리 수행 | `PUSH_EXECUTING` | 쓰레기를 미는 중 |
| 밀기 결과 확인 | `PUSH_VERIFYING` | 밀기 성공 여부 확인 |
| 흡입 대상 접근 | `SUCTION_APPROACHING` | 흡입 대상 쓰레기로 접근 |
| 흡입 처리 수행 | `SUCTION_EXECUTING` | 쓰레기를 흡입 중 |
| 흡입 결과 확인 | `SUCTION_VERIFYING` | 흡입 성공 여부 확인 |
| 표현 | `EXPRESSING` | 음성, 동작 등 사용자 표현 |
| 종료 | `ENDED` | 시작 위치로 복귀한 뒤 동작을 종료한 상태 |
| 오류 | `ERROR` | 복구 가능한 오류 발생 |
| 비상정지 | `EMERGENCY_STOPPED` | 즉시 정지 상태 |

Phase 3의 첫 구현은 `IDLE` 기본값으로 시작하고, 입력된 초기 상태가 위 목록에 없으면 경고 로그를 남긴 뒤 `IDLE`로 대체한다.

```text
알 수 없는 로봇 상태 '...'를 IDLE로 대체
```

실제 상태 전이는 Phase 4 이후 command/navigation 연동에서 확장한다.

## MQTT 출력

topic:

```text
eco-turtle/robots/{robot_id}/status
```

예:

```text
eco-turtle/robots/turtle_small_001/status
```

이 topic은 `robot_status_publisher`가 publish한다. 백엔드는 아래 wildcard로 여러 로봇의 상태를 구독할 수 있다.

```text
eco-turtle/robots/+/status
```

## heartbeat payload

`heartbeat`는 최소 생존 신호다.

payload 예:

```json
{
  "message_id": "msg_20260516_ab12cd",
  "type": "heartbeat",
  "robot_id": "turtle_small_001",
  "robot_name": "작은 거북이",
  "timestamp": "2026-05-16T10:00:00+09:00",
  "data": {
    "state": "IDLE",
    "plogging_id": "plogging_20260516_001"
  }
}
```

초기 필수값:

| 필드 | 값 |
|---|---|
| `type` | `heartbeat` |
| `robot_id` | 환경변수 또는 ROS parameter |
| `robot_name` | 환경변수 또는 ROS parameter |
| `data.state` | 현재 로봇 대표 상태 |
| `data.plogging_id` | 현재 플로깅 id |

## robot_status payload

`robot_status`는 로봇 상태 snapshot이다.

payload 예:

```json
{
  "message_id": "msg_20260516_cd34ef",
  "type": "robot_status",
  "robot_id": "turtle_small_001",
  "robot_name": "작은 거북이",
  "timestamp": "2026-05-16T10:00:05+09:00",
  "data": {
    "state": "IDLE",
    "plogging_id": "plogging_20260516_001",
    "battery_percent": null,
    "position": {
      "x": 0.0,
      "y": 0.0,
      "z": 0.0
    },
    "orientation": {
      "yaw": 0.0
    }
  }
}
```

초기 구현에서는 실제 센서/위치 topic을 붙이지 않으므로 다음 기본값을 사용한다.

| 필드 | 초기값 | 이유 |
|---|---|---|
| `data.state` | `IDLE` | 기본 대표 상태 |
| `data.plogging_id` | 환경변수 또는 ROS parameter | 현재 세션 식별 |
| `data.battery_percent` | `null` | battery topic 미연동 |
| `data.position` | `{x: 0.0, y: 0.0, z: 0.0}` | localization 미연동 |
| `data.orientation` | `{yaw: 0.0}` | localization 미연동 |

나중에 실제 pose topic이 붙으면 `position`, `orientation`은 odom 또는 map 기준 좌표로 갱신한다.

## 실제 위치 topic 연동 방법

초기 구현에서는 `position`, `orientation`을 기본값으로 publish한다. 실제 위치를 붙이려면 `robot_status_publisher.py`가 ROS2 odometry topic을 subscribe해서 마지막 pose를 저장하고, `robot_status` publish 시 그 값을 넣으면 된다.

현재 workspace 기준 위치 후보는 다음과 같다.

| topic | 메시지 타입 | 의미 | 추천도 |
|---|---|---|---|
| `/odom` | `nav_msgs/msg/Odometry` | Gazebo 또는 raw odom 성격의 기본 odometry | 시뮬레이션/초기 테스트용 |
| `/wheel/odometry` | `nav_msgs/msg/Odometry` | encoder tick을 바퀴 odometry로 변환한 중간 결과 | 디버깅/중간 확인용 |
| `/odometry/local` | `nav_msgs/msg/Odometry` | EKF가 wheel/IMU 등을 융합한 local odometry 결과 | 실제 status 보고 우선 후보 |

최종 권장 후보는 `/odometry/local`이다.

```text
/wheel/odometry + /imu/data
  -> robot_localization EKF
  -> /odometry/local
  -> robot_status_publisher
  -> MQTT robot_status
```

이유:

- `/odom`은 Gazebo나 raw odometry 성격이 강하다.
- `/wheel/odometry`는 encoder 기반 중간 결과라 IMU 보정이 빠질 수 있다.
- `/odometry/local`은 EKF 이후 결과라 로봇 상태 보고에 더 적합하다.

구현 시 추가할 의존성:

```xml
<exec_depend>nav_msgs</exec_depend>
```

구현 흐름:

```python
from nav_msgs.msg import Odometry

self.create_subscription(
    Odometry,
    "/odometry/local",
    self._on_odometry,
    10,
)
```

callback에서는 `Odometry`의 pose를 읽는다.

```python
def _on_odometry(self, msg: Odometry) -> None:
    p = msg.pose.pose.position
    q = msg.pose.pose.orientation

    self.current_position = {
        "x": float(p.x),
        "y": float(p.y),
        "z": float(p.z),
    }
    self.current_orientation = {
        "yaw": self._yaw_from_quaternion(q.x, q.y, q.z, q.w),
    }
```

quaternion은 MQTT payload에 바로 넣지 않고 yaw만 뽑아서 보낸다.

```python
import math

def _yaw_from_quaternion(self, x, y, z, w):
    siny_cosp = 2.0 * (w * z + x * y)
    cosy_cosp = 1.0 - 2.0 * (y * y + z * z)
    return math.atan2(siny_cosp, cosy_cosp)
```

실제 구현 시에는 topic 이름을 parameter로 빼두는 것이 좋다.

| 값 | ROS parameter | 기본값 |
|---|---|---|
| odometry topic | `odometry_topic` | `/odometry/local` |

이렇게 하면 Gazebo 테스트에서는 `/odom`, 실제 로봇에서는 `/odometry/local`처럼 실행 환경에 따라 바꿀 수 있다.

## 발행 주기

초기 권장값:

| 메시지 | 기본 주기 | 이유 |
|---|---|---|
| `heartbeat` | 1초 | 로봇 생존 여부를 빠르게 판단 |
| `robot_status` | 5초 | 상태 snapshot은 heartbeat보다 낮은 빈도로 충분 |

상태가 바뀌는 구조가 붙으면 `robot_status`는 주기 publish와 별도로 상태 변경 시 즉시 publish하는 것을 검토한다.

### 주기 정하는 기준

주기는 "백엔드가 얼마나 빨리 로봇 오프라인을 알아야 하는가"를 기준으로 정한다.

```text
heartbeat interval:
  로봇이 생존 신호를 보내는 간격

offline timeout:
  heartbeat를 몇 초 동안 못 받으면 오프라인으로 볼지
```

예:

```text
heartbeat interval = 1초
offline timeout = 3~5초

1초마다 heartbeat를 보냄
3~5초 동안 heartbeat가 안 옴
-> 백엔드가 로봇 오프라인으로 판단
```

상황별 대략적인 기준:

| 상황 | heartbeat | offline 판단 |
|---|---:|---:|
| 실시간 제어/로봇 상태 모니터링 중요 | 1초 | 3~5초 |
| 일반 IoT 상태 확인 | 5초 | 15~30초 |
| 배터리/저전력 장치 | 10~60초 | 30초~수분 |
| 서버 부하 최소화가 더 중요 | 10초 이상 | 30초 이상 |

Eco Turtle은 자율주행, 수동제어, 상태 모니터링이 모두 필요하므로 heartbeat는 1초를 기본값으로 둔다. `heartbeat` payload는 작기 때문에 1초 주기로 보내도 부담이 작다.

`robot_status`는 위치, 배터리, 자세 같은 snapshot을 담기 때문에 heartbeat보다 낮은 빈도로 보낸다. 초기 기본값은 5초이며, 위치를 더 촘촘히 보고해야 하면 2초 정도까지 줄이는 것을 검토한다.

## dev 테스트 절차

Phase 3는 mock ROS2 topic이 필요 없다. `robot_status_publisher` 노드가 켜지면 timer에 의해 `heartbeat`와 `robot_status`를 자동으로 publish한다.

테스트 방식은 broker와 node를 어디에서 실행하느냐에 따라 나뉜다.

| 방식 | broker 실행 위치 | node 실행 위치 | `MQTT_HOST` | 언제 쓰나 |
|---|---|---|---|---|
| A. Jetson 단독 | Jetson Docker | Jetson | `localhost` | 실제 로봇 환경에서 빠르게 확인 |
| B. Ubuntu 노트북 단독 | Ubuntu 노트북 Docker | Ubuntu 노트북 | `localhost` | Jetson 없이 개발 PC에서 확인 |
| C. Jetson -> Ubuntu 노트북 broker | Ubuntu 노트북 Docker | Jetson | 노트북 IP | 노트북에서 MQTT 메시지를 편하게 보고 싶을 때 |

### 공통 1. Docker broker 준비

broker를 띄울 장비에서 Docker 상태를 확인한다.

```bash
docker --version
docker ps
docker ps -a
```

`permission denied while trying to connect to the docker API`가 나오면 현재 터미널 세션에 Docker 권한이 적용되지 않은 상태다.

증상:

```text
permission denied while trying to connect to the docker API at unix:///var/run/docker.sock
```

`sudo usermod -aG docker $USER`는 성공해도 현재 터미널의 `groups` 출력에는 바로 반영되지 않는다. VS Code 터미널만 닫았다 열어도 GUI 로그인 세션이 그대로라면 반영되지 않을 수 있다.

먼저 docker 그룹과 현재 세션 그룹을 확인한다.

```bash
getent group docker
groups
```

정상 예:

```text
docker:x:999:ssafy
```

`getent group docker`에 현재 사용자가 들어 있는데 `groups`에는 `docker`가 없으면 그룹 추가는 됐지만 현재 세션에 아직 반영되지 않은 것이다.

현재 터미널에서 바로 반영하려면:

```bash
newgrp docker
```

그 다음 확인한다.

```bash
groups
docker ps
```

만약 `getent group docker`에 현재 사용자가 보이지 않으면 다시 추가한다.

```bash
sudo usermod -aG docker $USER
getent group docker
```

그래도 docker 그룹이 없으면 그룹을 만들고 다시 추가한다.

```bash
sudo groupadd docker
sudo usermod -aG docker $USER
getent group docker
```

가장 확실한 영구 반영 방법은 Ubuntu 로그아웃 후 다시 로그인하는 것이다. `getent group docker`에 사용자가 보이면 설정은 된 것이고, 재로그인 후부터는 매번 `newgrp docker`를 치지 않아도 된다.

### 공통 2. dev broker 실행

broker를 띄울 장비에서 `dev-mqtt`를 실행한다.

```bash
docker start dev-mqtt
```

`dev-mqtt` 컨테이너가 없으면 새로 만든다.

```bash
docker run -d --name dev-mqtt -p 1883:1883 eclipse-mosquitto:2.0 \
  sh -c 'printf "listener 1883\nallow_anonymous true\n" > /mosquitto/config/mosquitto.conf && mosquitto -c /mosquitto/config/mosquitto.conf'
```

정상 상태:

```text
dev-mqtt   Up ...   0.0.0.0:1883->1883/tcp
```

### 공통 3. subscribe 창 열기

broker를 띄운 장비에서 별도 터미널을 열고 status topic을 구독한다.

```bash
docker exec -it dev-mqtt mosquitto_sub -t 'eco-turtle/robots/+/status' -v
```

### 공통 4. ROS2 workspace 빌드

node를 실행할 장비에서 빌드한다. Jetson에서 실행하면 Jetson에서, Ubuntu 노트북 단독 테스트면 노트북에서 실행한다.

Jetson:

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws

source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_mqtt_bridge
source install/setup.bash
```

Ubuntu 노트북:

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws

source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_mqtt_bridge
source install/setup.bash
```

### 공통 5. 공통 환경변수 설정

node를 실행할 장비에서 설정한다.

```bash
export MQTT_PORT=1883
export MQTT_USE_TLS=false
export MQTT_USERNAME=
unset IOT_MQTT_PASSWORD

export ROBOT_ID=turtle_small_001
export ROBOT_NAME="작은 거북이"
export PLOGGING_ID=plogging_20260516_001
export ROBOT_INITIAL_STATE=IDLE
```

`MQTT_HOST`는 테스트 방식별로 다르게 설정한다.

### A. Jetson 단독 테스트

구조:

```text
Jetson
  Docker mosquitto localhost:1883
  robot_status_publisher
```

Jetson에서 broker와 node를 모두 실행한다.

```bash
export MQTT_HOST=localhost
```

Jetson에서 node 실행:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge robot_status_publisher
```

예상 로그:

```text
robot_status_publisher 시작: eco-turtle/robots/turtle_small_001/status (state=IDLE, heartbeat=1.0s, status=5.0s, mqtt=localhost:1883, tls=False)
```

### B. Ubuntu 노트북 단독 테스트

구조:

```text
Ubuntu laptop
  Docker mosquitto localhost:1883
  robot_status_publisher
```

Ubuntu 노트북에서 broker와 node를 모두 실행한다. Jetson 없이 MQTT status payload 형태를 확인할 때 사용한다.

```bash
export MQTT_HOST=localhost
```

Ubuntu 노트북에서 node 실행:

```bash
source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge robot_status_publisher
```

예상 로그:

```text
robot_status_publisher 시작: eco-turtle/robots/turtle_small_001/status (state=IDLE, heartbeat=1.0s, status=5.0s, mqtt=localhost:1883, tls=False)
```

### C. Jetson -> Ubuntu 노트북 broker 테스트

구조:

```text
Jetson
  robot_status_publisher
    |
    v
Ubuntu laptop
  Docker mosquitto <노트북_IP>:1883
  mosquitto_sub
```

Ubuntu 노트북에서 broker와 subscribe 창을 열어둔다.

노트북 IP 확인:

```bash
hostname -I
```

예:

```text
10.92.221.4 172.17.0.1 ...
```

이때 `10.92.221.4`처럼 같은 네트워크에서 접근 가능한 IPv4 주소를 사용한다. `172.17.0.1`은 Docker 내부 네트워크 주소라 Jetson에서 broker 접속용으로 쓰지 않는다.

Jetson에서 노트북 broker 접근 확인:

```bash
nc -vz <노트북_IP> 1883
```

Jetson에서 환경변수 설정:

```bash
export MQTT_HOST=<노트북_IP>
```

예:

```bash
export MQTT_HOST=10.92.221.4
```

Jetson에서 node 실행:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge robot_status_publisher
```

예상 로그:

```text
robot_status_publisher 시작: eco-turtle/robots/turtle_small_001/status (state=IDLE, heartbeat=1.0s, status=5.0s, mqtt=<노트북_IP>:1883, tls=False)
```

### 기대 결과

subscribe 창에 아래 topic이 반복해서 보여야 한다.

```text
eco-turtle/robots/turtle_small_001/status {"message_id":...,"type":"heartbeat",...}
eco-turtle/robots/turtle_small_001/status {"message_id":...,"type":"robot_status",...}
```

기대 주기:

```text
heartbeat:
  약 1초마다 수신

robot_status:
  약 5초마다 수신
```

## 구현 순서

1. `mqtt_messages.py`에 `heartbeat`, `robot_status` payload builder 추가
2. `robot_status_publisher.py` 노드 추가
3. `setup.py` console script 등록
4. launch 파일 추가
5. colcon build 확인
6. Docker mosquitto dev broker에서 `status` topic 수신 확인
7. Jetson -> 노트북 broker 수신 확인

## Phase 3 완료 기준

- `robot_status_publisher.py`가 추가되어 있다.
- `ros2 run trashbot_mqtt_bridge robot_status_publisher`로 실행 가능하다.
- `heartbeat`가 `eco-turtle/robots/{robot_id}/status`로 주기 publish된다.
- `robot_status`가 `eco-turtle/robots/{robot_id}/status`로 주기 publish된다.
- dev broker에서 `heartbeat`, `robot_status` payload를 확인할 수 있다.
- Jetson -> 노트북 broker 테스트에서 노트북 `mosquitto_sub`로 status payload를 확인할 수 있다.

## 다음 Phase 예정

Phase 4에서는 서버 명령을 로봇 내부 ROS2 topic으로 전달하는 command bridge를 구현한다.

예상 작업:

- `eco-turtle/robots/{robot_id}/commands` subscribe
- `command` payload 파싱
- ROS2 `/commands` 또는 navigation/control topic으로 전달
- `command_result` publish
- `manual-control` topic 확장 검토
