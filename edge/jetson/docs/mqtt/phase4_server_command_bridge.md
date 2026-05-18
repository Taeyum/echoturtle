# Phase 4: Server Command Bridge

날짜: 2026-05-17  
범위: Jetson ROS2 workspace  
패키지: `trashbot_mqtt_bridge`

## 목표

Phase 4의 목표는 백엔드가 MQTT로 보낸 서버 명령을 Jetson 내부 ROS2 topic으로 전달하는 command bridge 노드를 구현하는 것이다.

```text
Backend
  -> eco-turtle/robots/{robot_id}/commands
  -> server_command_bridge
  -> /commands
  -> navigation / control / scenario node
```

Phase 2와 Phase 3는 Jetson이 서버로 메시지를 보내는 방향이었다.

```text
Phase 2:
  ROS2 -> MQTT
  trash_detected 보고

Phase 3:
  timer -> MQTT
  heartbeat / robot_status 보고
```

Phase 4는 반대 방향이다.

```text
Phase 4:
  MQTT -> ROS2
  서버 명령 수신
```

즉 백엔드가 "배회 시작", "쓰레기 처리", "정지", "플로깅 종료" 같은 명령을 보내면 Jetson이 이를 받아 로봇 내부 노드가 처리할 수 있는 ROS2 topic으로 넘긴다.

## 참고 API 계약

기준 문서:

```text
edge/jetson/ai/docs/api/messages/message_schema.md
edge/jetson/ai/docs/api/transport/mqtt_topics.md
edge/jetson/ai/docs/api/transitions/state_transition_events.md
```

관련 MQTT topic:

```text
eco-turtle/robots/{robot_id}/commands
```

관련 payload type:

| type | 방향 | 용도 |
|---|---|---|
| `command` | 서버 -> 로봇 | 자율주행, 정지, 청소 등 명령 전달 |

payload 예:

```json
{
  "message_id": "msg_20260507_000301",
  "type": "command",
  "command_id": "cmd_0001",
  "timestamp": "2026-05-07T10:30:05+09:00",
  "data": {
    "action": "START_PATROL"
  }
}
```

## 입력과 출력

여기서 입력과 출력은 파일 입출력이 아니다. `server_command_bridge` 노드가 어느 통신에서 데이터를 받아서 어느 통신으로 보내는지를 뜻한다.

```text
입력: MQTT topic
출력: ROS2 topic
```

```text
Backend
  -> MQTT commands topic
  -> server_command_bridge
  -> ROS2 /commands topic
```

### MQTT 입력

topic:

```text
eco-turtle/robots/{robot_id}/commands
```

이 topic은 백엔드가 publish한다. Jetson의 `server_command_bridge`는 이 topic을 subscribe한다.

```text
backend가 publish
server_command_bridge가 subscribe
```

초기 구현에서는 payload가 다음 조건을 만족할 때만 ROS2로 전달한다.

| 조건 | 이유 |
|---|---|
| JSON으로 파싱 가능 | MQTT payload는 문자열이므로 JSON 검증 필요 |
| 최상위 값이 object | command envelope는 JSON object |
| `type == "command"` | 같은 topic에 다른 타입이 들어와도 무시 |
| `command_id`가 비어 있지 않은 문자열 | 명령 추적에 필요 |
| `data.action`이 비어 있지 않은 문자열 | 실제 수행할 명령 종류 |

조건을 만족하지 않으면 경고 로그를 남기고 무시한다.

### ROS2 출력

topic:

```text
/commands
```

메시지 타입:

```text
std_msgs/msg/String
```

초기 구현에서는 MQTT command JSON을 그대로 문자열로 담아 `/commands`에 publish한다.

```text
server_command_bridge가 publish
navigation / control / scenario node가 subscribe
```

예를 들어 MQTT로 받은 command가 아래와 같다면:

```json
{
  "message_id": "msg_20260507_000301",
  "type": "command",
  "command_id": "cmd_0001",
  "timestamp": "2026-05-07T10:30:05+09:00",
  "data": {
    "action": "START_PATROL"
  }
}
```

ROS2 `/commands`에는 같은 JSON이 `String.data`로 들어간다.

## 왜 `std_msgs/msg/String`으로 시작하는가?

Phase 4의 1차 목표는 서버 명령이 Jetson 안으로 들어오는 통신 경로를 검증하는 것이다.

처음부터 action별 custom message를 만들면 다음 결정을 모두 먼저 해야 한다.

- `START_PATROL`, `CLEAN_TRASH`, `STOP`, `END_PLOGGING`을 어떤 message type으로 나눌지
- 쓰레기 위치, 쓰레기 id, cleaning method를 어떤 필드로 고정할지
- navigation/control/scenario node 중 누가 최종 소비자인지
- 명령 결과를 action result로 받을지 topic으로 받을지

아직 내부 소비자가 완전히 고정되지 않은 상태에서는 JSON 문자열로 넘기는 방식이 가장 유연하다.

```text
장점:
  서버 계약을 그대로 ROS2 내부로 전달할 수 있음
  테스트가 단순함
  후속 node가 필요한 필드만 파싱해서 쓸 수 있음

단점:
  컴파일 타임 타입 검증은 없음
  소비자 node가 JSON 파싱을 직접 해야 함
```

나중에 command 소비자가 안정되면 `/commands`를 custom message나 action interface로 바꾸는 것이 좋다.

## 구현 파일

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/server_command_bridge.py
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/launch/server_command_bridge.launch.py
```

관련 수정 파일:

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/mqtt_client.py
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/setup.py
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/package.xml
```

## 구현 파일 설명

### `mqtt_client.py`

Phase 1의 MQTT client는 publish와 subscribe 메서드는 있었지만, MQTT 메시지를 받았을 때 실행할 callback을 외부에서 등록하는 기능은 없었다.

Phase 4에서 서버 명령을 받으려면 paho MQTT의 `on_message` callback을 등록해야 한다.

```python
def set_message_callback(self, callback: Callable[..., None]) -> None:
    self._client.on_message = callback
```

이 메서드는 bridge node가 직접 paho client 내부에 접근하지 않도록 만든 얇은 wrapper다.

```text
server_command_bridge
  -> EchoTurtleMqttClient.set_message_callback(...)
  -> paho client.on_message 등록
```

### `server_command_bridge.py`

`server_command_bridge.py`는 Phase 4의 메인 노드다.

역할:

1. MQTT broker에 연결한다.
2. `eco-turtle/robots/{robot_id}/commands` topic을 subscribe한다.
3. MQTT payload를 JSON으로 파싱한다.
4. `type == "command"`인지 검증한다.
5. `command_id`, `data.action`이 있는지 확인한다.
6. 유효한 command를 ROS2 `/commands` topic으로 publish한다.

### `ServerCommand`

```python
@dataclass(frozen=True)
class ServerCommand:
    message_id: str
    command_id: str
    action: str
    raw: dict[str, Any]
```

`ServerCommand`는 MQTT payload에서 필요한 command 정보를 꺼내 담는 데이터 객체다.

| 필드 | 의미 |
|---|---|
| `message_id` | MQTT envelope id |
| `command_id` | 서버가 명령 추적에 사용하는 id |
| `action` | 수행할 명령 종류 |
| `raw` | 원본 JSON dict |

```python
@property
def ros_payload(self) -> str:
    return json.dumps(self.raw, ensure_ascii=False, separators=(",", ":"))
```

`ros_payload`는 원본 JSON을 ROS2 `String.data`에 넣을 수 있는 문자열로 바꾼다.

`ensure_ascii=False`는 한글이 `\uXXXX` 형태로 깨져 보이지 않게 한다.

### `parse_command_payload()`

```python
def parse_command_payload(payload: str) -> Optional[ServerCommand]:
```

MQTT payload 문자열을 받아 `ServerCommand`로 바꾸는 함수다.

성공하면 `ServerCommand`, 실패하면 `None`을 반환한다.

검증 흐름:

```text
payload 문자열
  -> json.loads()
  -> dict인지 확인
  -> type == "command" 확인
  -> command_id 확인
  -> data dict 확인
  -> data.action 확인
  -> ServerCommand 생성
```

`Optional[ServerCommand]`는 반환값이 `ServerCommand`일 수도 있고 `None`일 수도 있다는 뜻이다.

### `ServerCommandBridge(Node)`

```python
class ServerCommandBridge(Node):
```

`ServerCommandBridge`는 ROS2 node class다. `Node`를 상속하므로 parameter, publisher, logger를 사용할 수 있다.

초기화 흐름:

```text
1. node 이름 설정
2. robot_id / command_topic parameter 선언
3. ROS2 /commands publisher 생성
4. MQTT client 생성
5. MQTT on_message callback 등록
6. MQTT broker 연결
7. commands topic subscribe
8. 시작 로그 출력
```

```python
self.command_pub = self.create_publisher(String, self.command_topic, 10)
```

ROS2 `/commands` publisher를 만든다.

| 인자 | 의미 |
|---|---|
| `String` | 메시지 타입 |
| `self.command_topic` | 기본값 `/commands` |
| `10` | QoS queue depth |

```python
self.mqtt.set_message_callback(self._on_mqtt_message)
self.mqtt.connect()
self.mqtt.subscribe(self.topics.commands)
```

MQTT 메시지가 들어오면 `_on_mqtt_message()`가 호출되도록 등록하고, broker에 연결한 뒤 command topic을 subscribe한다.

### `_on_mqtt_message()`

```python
def _on_mqtt_message(self, _client, _userdata, msg) -> None:
```

paho MQTT가 메시지를 받으면 호출하는 callback이다.

```python
payload = msg.payload.decode("utf-8", errors="replace")
```

MQTT payload는 byte 형태로 들어오므로 문자열로 decode한다.

```python
command = parse_command_payload(payload)
if command is None:
    self.get_logger().warn(...)
    return
```

유효한 command가 아니면 ROS2로 넘기지 않는다.

```python
ros_msg = String()
ros_msg.data = command.ros_payload
self.command_pub.publish(ros_msg)
```

유효한 command면 원본 JSON을 `std_msgs/msg/String`에 담아 `/commands`로 publish한다.

## 환경변수와 ROS 파라미터

| 값 | ROS parameter | 환경변수 | 기본값 |
|---|---|---|---|
| 로봇 id | `robot_id` | `ROBOT_ID` | `turtle_small_001` |
| ROS2 command topic | `command_topic` | `ROS_COMMAND_TOPIC` | `/commands` |

MQTT 연결 설정은 Phase 1의 `MqttSettings.from_env()`를 사용한다.

| 환경변수 | dev 예시 | prod 기본값 |
|---|---|---|
| `MQTT_HOST` | `localhost` 또는 노트북 IP | `echoturtle.kr` |
| `MQTT_PORT` | `1883` | `8883` |
| `MQTT_USE_TLS` | `false` | `true` |
| `MQTT_USERNAME` | 비워도 됨 | `iot-server` |
| `IOT_MQTT_PASSWORD` | 없음 | 운영 비밀번호 |

## 빌드 확인

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws

colcon build --symlink-install --packages-select trashbot_mqtt_bridge
source install/setup.bash
```

성공 기준:

```text
Finished <<< trashbot_mqtt_bridge
Summary: 1 package finished
```

실행 파일 확인:

```bash
ros2 pkg executables trashbot_mqtt_bridge
```

기대 항목:

```text
trashbot_mqtt_bridge server_command_bridge
trashbot_mqtt_bridge robot_status_publisher
trashbot_mqtt_bridge trash_event_bridge
```

## 파싱 로직 단독 확인

MQTT broker 없이도 command payload 파싱 함수는 확인할 수 있다.

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/src/trashbot_mqtt_bridge
source /opt/ros/humble/setup.bash

python3 - <<'PY'
from trashbot_mqtt_bridge.server_command_bridge import parse_command_payload

payload = '''
{
  "message_id": "msg_20260517_000301",
  "type": "command",
  "command_id": "cmd_0001",
  "timestamp": "2026-05-17T10:30:05+09:00",
  "data": {
    "action": "START_PATROL"
  }
}
'''

command = parse_command_payload(payload)
print(command)
print(command.ros_payload)
PY
```

기대 결과:

```text
ServerCommand(message_id='msg_20260517_000301', command_id='cmd_0001', action='START_PATROL', ...)
{"message_id":"msg_20260517_000301","type":"command",...}
```

## dev MQTT 테스트 절차

Phase 4는 MQTT subscribe와 ROS2 publish를 동시에 확인해야 한다.

먼저 `command`와 `/commands`를 구분한다.

```text
command:
  서버가 로봇에게 보내는 명령 메시지 타입/내용

/commands:
  Jetson 내부 ROS2 노드들이 명령을 주고받기 위해 쓰는 topic 이름
```

예:

```text
MQTT payload의 type=command:
  "순찰 시작해" 같은 명령 편지

ROS2 topic /commands:
  Jetson 내부 노드들이 보는 명령 게시판
```

`server_command_bridge`는 MQTT command를 받아 ROS2 `/commands`로 publish한다.

```text
MQTT command 메시지
  -> server_command_bridge
  -> ROS2 /commands topic
```

각 터미널의 역할은 다음과 같다.

| 터미널 | 실행하는 것 | 역할 |
|---|---|---|
| 1 | `server_command_bridge` | 실제 bridge 노드. MQTT command를 받아 ROS2 `/commands`로 publish |
| 2 | `ros2 topic echo /commands` | 테스트용 ROS2 구독 CLI. `/commands`로 나온 메시지를 화면에 출력 |
| 3 | `docker exec ... mosquitto_pub` | 테스트용 서버 역할. MQTT command를 broker에 publish |

`ros2 topic echo /commands`는 서버를 구독하는 노드가 아니다. ROS2 `/commands` 게시판에 무엇이 올라오는지 화면에 보여주는 CLI 도구다.

테스트 구조는 아래처럼 이해하면 된다.

```text
mosquitto_pub
  -> Docker mosquitto broker
  -> server_command_bridge
  -> /commands
  -> ros2 topic echo /commands
```

테스트에서는 `mosquitto_pub`이 백엔드 역할을 대신하고, `ros2 topic echo`가 command consumer 역할을 임시로 대신한다.

### 1. dev broker 실행

broker를 띄울 장비에서 실행한다.

```bash
docker start dev-mqtt
```

없으면 새로 만든다.

```bash
docker run -d --name dev-mqtt -p 1883:1883 eclipse-mosquitto:2.0 \
  sh -c 'printf "listener 1883\nallow_anonymous true\n" > /mosquitto/config/mosquitto.conf && mosquitto -c /mosquitto/config/mosquitto.conf'
```

확인:

```bash
docker ps
```

### 2. `server_command_bridge` 실행

bridge를 먼저 실행한다. 이 노드가 떠야 ROS2 `/commands` publisher가 생긴다.

노트북 단독 테스트:

```bash
export MQTT_HOST=localhost
export MQTT_PORT=1883
export MQTT_USE_TLS=false
export MQTT_USERNAME=
unset IOT_MQTT_PASSWORD

export ROBOT_ID=turtle_small_001

source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge server_command_bridge
```

Jetson 단독 테스트:

```bash
export MQTT_HOST=localhost
export MQTT_PORT=1883
export MQTT_USE_TLS=false
export MQTT_USERNAME=
unset IOT_MQTT_PASSWORD

export ROBOT_ID=turtle_small_001

source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge server_command_bridge
```

launch로 실행:

```bash
ros2 launch trashbot_mqtt_bridge server_command_bridge.launch.py
```

### 3. ROS2 `/commands` echo 창 열기

별도 터미널에서 실행한다.

```bash
source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic echo /commands
```

만약 bridge 실행 전에 `ros2 topic echo /commands`를 실행하면 아래 메시지가 나올 수 있다.

```text
WARNING: topic [/commands] does not appear to be published yet
Could not determine the type for the passed topic
```

이 메시지는 아직 `/commands` publisher가 없어서 ROS2가 topic 타입을 알 수 없다는 뜻이다. bridge를 먼저 실행하거나 타입을 명시하면 된다.

```bash
ros2 topic echo /commands std_msgs/msg/String
```

Jetson에서는 source 경로가 다르다.

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic echo /commands
```

### 4. MQTT command publish

broker가 떠 있는 장비에서 다른 터미널을 열고 command를 보낸다.

```bash
docker exec dev-mqtt mosquitto_pub \
  -t 'eco-turtle/robots/turtle_small_001/commands' \
  -m '{"message_id":"msg_20260517_000301","type":"command","command_id":"cmd_0001","timestamp":"2026-05-17T10:30:05+09:00","data":{"action":"START_PATROL"}}'
```

### 5. 기대 결과

`server_command_bridge` 로그:

```text
server command 수신: message_id=msg_20260517_000301 command_id=cmd_0001 action=START_PATROL -> /commands
```

`ros2 topic echo /commands` 출력:

```yaml
data: '{"message_id":"msg_20260517_000301","type":"command","command_id":"cmd_0001","timestamp":"2026-05-17T10:30:05+09:00","data":{"action":"START_PATROL"}}'
---
```

이 출력이 보이면 서버 명령이 MQTT에서 ROS2 내부 topic으로 들어오는 경로가 확인된 것이다.

## Docker 권한 영구 반영 문제 해결

Docker 권한을 설정했는데도 `docker ps`에서 아래 오류가 날 수 있다.

```text
permission denied while trying to connect to the docker API at unix:///var/run/docker.sock
```

이때 확인할 값은 세 가지다.

```bash
getent group docker
id -nG
ls -l /var/run/docker.sock
```

예시:

```text
getent group docker
docker:x:139:ssafy

id -nG
ssafy adm cdrom sudo dip plugdev lpadmin lxd sambashare

ls -l /var/run/docker.sock
srw-rw---- 1 root docker ... /var/run/docker.sock
```

이 상태는 시스템 계정 DB에는 `ssafy`가 `docker` 그룹에 들어가 있지만, 현재 로그인 세션에는 아직 `docker` 그룹이 반영되지 않은 상태다.

```text
getent group docker:
  계정 설정 기준. ssafy가 docker 그룹에 들어가 있음

id -nG:
  현재 터미널 세션 기준. docker가 없으면 아직 미반영

/var/run/docker.sock:
  root:docker 이고 group write 권한이 있어야 정상
```

영구 반영 명령:

```bash
sudo usermod -aG docker $USER
```

현재 터미널에서 임시 반영:

```bash
newgrp docker
```

가장 확실한 영구 반영은 재부팅이다.

```bash
sudo reboot
```

재부팅 후 확인:

```bash
id -nG
docker ps
```

정상 예시:

```text
id -nG
ssafy adm cdrom sudo dip plugdev lpadmin lxd sambashare docker

docker ps
CONTAINER ID   IMAGE     COMMAND   CREATED   STATUS    PORTS     NAMES
```

재부팅 후에는 기존 Docker container가 꺼져 있을 수 있다. dev broker를 다시 확인하고 켠다.

```bash
docker ps -a
docker start dev-mqtt
docker ps
```

`dev-mqtt`가 없다면 새로 생성한다.

```bash
docker run -d --name dev-mqtt -p 1883:1883 eclipse-mosquitto:2.0 \
  sh -c 'printf "listener 1883\nallow_anonymous true\n" > /mosquitto/config/mosquitto.conf && mosquitto -c /mosquitto/config/mosquitto.conf'
```

## Jetson -> Ubuntu 노트북 broker 테스트

노트북에서 broker를 띄우고 Jetson에서 bridge를 실행하려면 `MQTT_HOST`를 노트북 IP로 설정한다.

노트북 IP 확인:

```bash
hostname -I
```

Jetson에서 접근 확인:

```bash
nc -vz <노트북_IP> 1883
```

Jetson 환경변수:

```bash
export MQTT_HOST=<노트북_IP>
export MQTT_PORT=1883
export MQTT_USE_TLS=false
export MQTT_USERNAME=
unset IOT_MQTT_PASSWORD
export ROBOT_ID=turtle_small_001
```

Jetson에서 bridge 실행:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge server_command_bridge
```

노트북에서 MQTT command publish:

```bash
docker exec dev-mqtt mosquitto_pub \
  -t 'eco-turtle/robots/turtle_small_001/commands' \
  -m '{"message_id":"msg_20260517_000301","type":"command","command_id":"cmd_0001","timestamp":"2026-05-17T10:30:05+09:00","data":{"action":"START_PATROL"}}'
```

Jetson에서 `ros2 topic echo /commands`로 메시지를 확인한다.

## `command_result`는 왜 아직 publish하지 않는가?

API 계약에는 `command_result`가 있다.

```text
command_result:
  로봇 -> 서버
  명령 수행 결과 보고
```

하지만 Phase 4의 `server_command_bridge`는 명령을 실제로 수행하는 노드가 아니다. 이 노드는 서버 명령을 ROS2 내부로 전달하는 입구 역할만 한다.

```text
server_command_bridge:
  명령을 받았음
  /commands로 전달했음

navigation/control/scenario node:
  실제 명령 수행
  성공/실패 판단 가능
```

따라서 bridge가 `command_result.success=true`를 바로 보내면 "명령을 전달했다"와 "명령을 실제로 성공했다"가 섞일 수 있다.

초기 구현에서는 `command_result`를 보내지 않는다. 후속 단계에서 실제 command consumer가 생기면 다음 구조로 확장한다.

```text
/commands
  -> command consumer
  -> /command_results
  -> command_result_bridge
  -> eco-turtle/robots/{robot_id}/events
```

## Phase 4 완료 기준

- `server_command_bridge.py`가 추가되어 있다.
- `ros2 run trashbot_mqtt_bridge server_command_bridge`로 실행 가능하다.
- `eco-turtle/robots/{robot_id}/commands`를 subscribe한다.
- `type=command` payload를 파싱할 수 있다.
- 유효한 command를 `/commands`로 publish한다.
- `ros2 topic echo /commands`에서 command JSON을 확인할 수 있다.
- 잘못된 JSON 또는 `type != command` payload는 ROS2로 publish하지 않는다.

## 다음 Phase 예정

다음 단계에서는 command를 실제 로봇 동작과 연결한다.

예상 작업:

- `/commands`를 구독하는 command consumer 설계
- `START_PATROL`, `STOP`, `END_PLOGGING`, `CLEAN_TRASH` action별 처리
- navigation/control topic 또는 action server와 연결
- 수행 결과를 `command_result`로 MQTT publish
- `manual-control` topic 수신 및 `/cmd_vel` 연동 검토
