# Learning: Phase 4 Server Command Bridge

날짜: 2026-05-17  
대상: MQTT subscribe callback과 ROS2 publish 흐름을 처음 보는 개발자  
범위: `server_command_bridge.py`, `mqtt_client.py`, `server_command_bridge.launch.py`

## Phase 4는 무엇을 배우는 단계인가?

Phase 4는 서버가 MQTT로 보낸 명령을 Jetson 내부 ROS2 topic으로 넘기는 단계다.

```text
Backend
  -> MQTT commands topic
  -> server_command_bridge
  -> ROS2 /commands topic
  -> navigation / control / scenario node
```

Phase 2와 Phase 3는 Jetson이 서버로 보내는 방향이었다.

```text
Phase 2:
  ROS2 /confirmed_trash
  -> MQTT trash_detected

Phase 3:
  ROS2 timer
  -> MQTT heartbeat / robot_status
```

Phase 4는 반대 방향이다.

```text
Phase 4:
  MQTT command
  -> ROS2 /commands
```

그래서 새로 보는 핵심은 두 가지다.

```text
1. MQTT subscribe callback
2. MQTT payload를 ROS2 String 메시지로 publish
```

## 파일별 역할

| 파일 | 역할 |
|---|---|
| `server_command_bridge.py` | MQTT command를 받아 ROS2 `/commands`로 publish하는 node |
| `mqtt_client.py` | paho MQTT client wrapper. Phase 4에서 message callback 등록 기능 추가 |
| `server_command_bridge.launch.py` | command bridge node 실행 설정 |
| `setup.py` | `ros2 run ... server_command_bridge` 실행 이름 등록 |
| `package.xml` | `std_msgs` 의존성 선언 |

## 전체 실행 흐름

```text
ros2 run trashbot_mqtt_bridge server_command_bridge
  -> setup.py console_scripts 확인
  -> server_command_bridge.py의 main() 실행
  -> rclpy.init()
  -> ServerCommandBridge() 객체 생성
  -> MQTT broker 연결
  -> commands topic subscribe
  -> rclpy.spin(node)
  -> MQTT 메시지 수신 시 _on_mqtt_message() 호출
  -> ROS2 /commands publish
```

Phase 4에서 중요한 점은 `rclpy.spin(node)`가 ROS2 timer/subscription만 기다리는 것이 아니라, 프로세스를 살아 있게 유지해 MQTT callback도 계속 받을 수 있게 만든다는 것이다.

MQTT 네트워크 처리는 paho의 background loop가 담당한다.

```python
self._client.loop_start()
```

이 코드는 `mqtt_client.py`의 `connect()` 안에서 실행된다.

## `mqtt_client.py` 변경 코드리뷰

Phase 1에서 만든 `EchoTurtleMqttClient`는 MQTT publish 중심이었다.

Phase 4에서는 서버 명령을 받아야 하므로 subscribe한 메시지가 도착했을 때 실행할 함수를 등록해야 한다.

### `Callable` import

```python
from typing import Any, Callable, Dict, Optional
```

`Callable`은 "호출 가능한 함수" 타입을 표현할 때 사용한다.

예를 들어 아래 method는 callback 함수를 인자로 받는다.

```python
def set_message_callback(self, callback: Callable[..., None]) -> None:
```

여기서 뜻은:

```text
callback:
  어떤 인자든 받을 수 있는 함수
  반환값은 None
```

`...`는 인자의 개수와 타입을 자세히 고정하지 않겠다는 뜻이다. paho MQTT callback은 버전이나 상황에 따라 인자 모양이 조금 달라질 수 있어서 유연하게 둔다.

### `subscribe()`

```python
def subscribe(self, topic: str, qos: Optional[int] = None) -> None:
    self._client.subscribe(
        topic,
        qos=self.settings.qos if qos is None else qos,
    )
```

MQTT topic을 구독하는 method다.

`qos`를 직접 넘기지 않으면 설정값의 기본 QoS를 사용한다.

```python
self.settings.qos if qos is None else qos
```

이 표현은 Python의 조건 표현식이다.

```text
qos가 None이면 self.settings.qos 사용
아니면 인자로 받은 qos 사용
```

Phase 4에서는 이 method로 아래 topic을 구독한다.

```text
eco-turtle/robots/{robot_id}/commands
```

### `set_message_callback()`

```python
def set_message_callback(self, callback: Callable[..., None]) -> None:
    self._client.on_message = callback
```

이 코드를 이해하려면 이름을 네 개로 나눠서 보면 좋다.

| 이름 | 정체 |
|---|---|
| `on_message` | paho MQTT client가 가진 callback 저장 자리 |
| `callback` | 그 자리에 넣을 함수를 받는 임시 parameter 이름 |
| `_on_mqtt_message` | 우리가 만든 실제 처리 함수 |
| `set_message_callback()` | callback 등록을 감싸주는 wrapper method |

`on_message`는 우리가 만든 함수가 아니다. paho MQTT client가 미리 정해둔 자리다.

```text
paho client:
  메시지를 받으면 on_message에 들어 있는 함수를 호출한다.
```

즉 `on_message`는 "메시지 오면 실행할 함수 보관함"이라고 보면 된다.

실제로 등록은 `server_command_bridge.py`에서 한다.

```python
self.mqtt.set_message_callback(self._on_mqtt_message)
```

이 줄의 뜻은 다음과 같다.

```text
MQTT 메시지가 오면
_on_mqtt_message 함수를 실행하도록 등록해줘
```

여기서 괄호를 붙이지 않는 것이 중요하다.

```python
self._on_mqtt_message
```

이것은 함수 자체를 넘기는 것이다. 아직 실행하지 않는다.

```python
self._on_mqtt_message()
```

이것은 함수를 지금 즉시 실행하는 것이다.

callback으로 등록할 때는 나중에 MQTT 메시지가 올 때 실행되어야 하므로 괄호 없이 넘긴다.

`server_command_bridge.py`에서 넘긴 함수는 `mqtt_client.py`의 `callback` parameter로 들어온다.

```python
def set_message_callback(self, callback: Callable[..., None]) -> None:
    self._client.on_message = callback
```

따라서 실제로는 아래처럼 연결되는 것과 같다.

```python
self._client.on_message = self._on_mqtt_message
```

paho MQTT가 나중에 메시지를 받으면 내부적으로 `on_message` 자리에 들어 있는 함수를 호출한다.

```text
MQTT 메시지 도착
  -> paho client가 self._client.on_message 확인
  -> 우리가 등록한 self._on_mqtt_message 실행
  -> payload 파싱
  -> ROS2 /commands publish
```

### 왜 wrapper method를 만들었나?

`set_message_callback()`은 wrapper method다.

wrapper method는 다른 코드나 내부 객체 사용법을 한 겹 감싸서 밖에서 쓰기 쉽게 만든 method다.

이 method가 실제로 하는 일은 한 줄이다.

```python
self._client.on_message = callback
```

그렇다면 밖에서 직접 이렇게 써도 될 것처럼 보인다.

```python
self.mqtt._client.on_message = self._on_mqtt_message
```

동작은 할 수 있다. 하지만 좋은 방식은 아니다.

`_client`는 `EchoTurtleMqttClient` 내부에서 쓰는 paho client 객체다. 이름 앞의 `_`는 Python 관례상 "내부용이니 밖에서 직접 만지지 말자"는 뜻이다.

그래서 외부 node에서는 내부 paho 객체를 직접 건드리지 않고 아래처럼 사용한다.

```python
self.mqtt.set_message_callback(self._on_mqtt_message)
```

이렇게 하면 `server_command_bridge.py`는 paho 내부 구조를 몰라도 된다.

```text
server_command_bridge
  -> set_message_callback(self._on_mqtt_message)
  -> paho client.on_message에 함수 등록
  -> MQTT 메시지 도착
  -> self._on_mqtt_message(...) 호출
```

wrapper method를 두는 이유는 다음과 같다.

| 이유 | 설명 |
|---|---|
| 내부 구현 숨김 | 외부 node가 paho의 `_client.on_message` 구조를 몰라도 됨 |
| 코드가 읽기 쉬움 | `set_message_callback()`만 봐도 메시지 callback 등록임을 알 수 있음 |
| 변경에 강함 | 나중에 MQTT 라이브러리를 바꿔도 wrapper 내부만 고치면 됨 |
| 실수 방지 | 외부 코드가 `_client`를 직접 건드리는 일을 줄임 |

예를 들어 나중에 paho가 아닌 다른 MQTT client를 쓰게 되면 내부 구현은 바뀔 수 있다.

```python
def set_message_callback(self, callback: Callable[..., None]) -> None:
    self._new_client.register_message_handler(callback)
```

그래도 외부 코드는 그대로 둘 수 있다.

```python
self.mqtt.set_message_callback(self._on_mqtt_message)
```

## `server_command_bridge.py` 코드리뷰

### import 부분

```python
import json
import os
import sys
from dataclasses import dataclass
from typing import Any, Optional
```

각 import의 역할은 다음과 같다.

| 코드 | 역할 |
|---|---|
| `json` | MQTT payload 문자열을 JSON dict로 파싱 |
| `os` | 환경변수 읽기 |
| `sys` | 시작 실패 메시지를 stderr로 출력 |
| `dataclass` | command 정보를 담는 데이터 객체 생성 |
| `Any` | JSON dict 안의 다양한 값 타입 표현 |
| `Optional` | 파싱 실패 시 `None` 반환 표현 |

```python
import rclpy
from rclpy.node import Node
from std_msgs.msg import String
```

ROS2 node를 만들고 `/commands` topic에 `String` 메시지를 publish하기 위한 import다.

`std_msgs/msg/String`은 ROS2에서 가장 단순한 문자열 메시지 타입이다.

### 기본값 상수

```python
DEFAULT_ROBOT_ID = "turtle_small_001"
DEFAULT_COMMAND_TOPIC = "/commands"
```

node 실행 시 별도 설정이 없을 때 사용할 기본값이다.

`robot_id`는 MQTT topic을 만들 때 사용한다.

```text
eco-turtle/robots/turtle_small_001/commands
```

`command_topic`은 ROS2로 publish할 topic이다.

```text
/commands
```

## `ServerCommand` dataclass

```python
@dataclass(frozen=True)
class ServerCommand:
    message_id: str
    command_id: str
    action: str
    raw: dict[str, Any]
```

`ServerCommand`는 MQTT payload에서 중요한 값을 꺼내 담는 객체다.

| 필드 | 의미 |
|---|---|
| `message_id` | MQTT envelope의 메시지 id |
| `command_id` | 서버가 명령을 추적하는 id |
| `action` | 실제 명령 종류 |
| `raw` | 원본 JSON dict |

`@dataclass`는 `__init__`, `__repr__` 같은 기본 method를 자동으로 만들어준다.

`frozen=True`는 객체를 만든 뒤 필드 값을 바꾸지 못하게 한다.

```text
ServerCommand는 "파싱 결과"이므로 중간에 바뀌지 않는 편이 안전하다.
```

### `ros_payload` property

```python
@property
def ros_payload(self) -> str:
    return json.dumps(self.raw, ensure_ascii=False, separators=(",", ":"))
```

`ros_payload`는 원본 JSON dict를 ROS2 `String.data`에 넣을 문자열로 바꾼다.

`@property`가 붙었기 때문에 함수처럼 호출하지 않고 속성처럼 읽는다.

```python
command.ros_payload
```

`json.dumps()`는 Python dict를 JSON 문자열로 바꾼다.

```python
ensure_ascii=False
```

한글이 있을 때 `\uXXXX` 형태로 바꾸지 않고 그대로 보이게 한다.

```python
separators=(",", ":")
```

JSON 문자열에서 불필요한 공백을 줄인다.

예:

```text
기본:
  {"type": "command", "command_id": "cmd_0001"}

separators 적용:
  {"type":"command","command_id":"cmd_0001"}
```

## `parse_command_payload()` 코드리뷰

```python
def parse_command_payload(payload: str) -> Optional[ServerCommand]:
```

MQTT payload 문자열을 받아 `ServerCommand`로 바꾸는 함수다.

반환 타입 `Optional[ServerCommand]`는 아래 뜻이다.

```text
성공:
  ServerCommand 반환

실패:
  None 반환
```

### JSON 파싱

```python
try:
    message = json.loads(payload)
except json.JSONDecodeError:
    return None
```

MQTT payload는 문자열이다. 서버와의 계약상 JSON이어야 하므로 `json.loads()`로 Python 객체로 바꾼다.

잘못된 JSON이면 `json.JSONDecodeError`가 발생한다.

```text
정상 JSON:
  {"type":"command"}
  -> dict

잘못된 JSON:
  {type:command}
  -> JSONDecodeError
```

`try/except`는 에러가 날 수 있는 코드를 안전하게 감싸는 문법이다.

여기서는 잘못된 payload 하나 때문에 node 전체가 죽으면 안 되므로 `None`을 반환하고 무시한다.

### JSON object인지 확인

```python
if not isinstance(message, dict):
    return None
```

JSON은 object뿐 아니라 list, string, number도 될 수 있다.

하지만 command envelope는 object여야 한다.

```json
{
  "type": "command",
  "command_id": "cmd_0001",
  "data": {
    "action": "START_PATROL"
  }
}
```

그래서 `dict`가 아니면 command로 보지 않는다.

### payload type 확인

```python
if message.get("type") != "command":
    return None
```

MQTT topic은 라우팅 역할만 하고, 실제 메시지 종류는 payload의 `type`으로 구분한다.

`message.get("type")`은 dict에서 `"type"` 값을 읽는다.

`[]` 대신 `.get()`을 쓰면 key가 없을 때 에러가 아니라 `None`이 나온다.

```python
message["type"]
```

위 방식은 key가 없으면 `KeyError`가 난다.

```python
message.get("type")
```

이 방식은 key가 없으면 `None`이 나온다.

### `command_id`와 `data` 확인

```python
command_id = message.get("command_id")
data = message.get("data")
if not isinstance(command_id, str) or not command_id:
    return None
if not isinstance(data, dict):
    return None
```

`command_id`는 비어 있지 않은 문자열이어야 한다.

```python
not command_id
```

이 조건은 빈 문자열 `""`도 걸러낸다.

`data`는 command의 세부 내용이 들어 있는 dict여야 한다.

### `action` 확인

```python
action = data.get("action")
if not isinstance(action, str) or not action:
    return None
```

`data.action`은 실제 명령 종류다.

예:

```text
START_PATROL
STOP
END_PLOGGING
CLEAN_TRASH
```

초기 구현에서는 action 값이 어떤 목록에 있는지까지는 검사하지 않는다.

이유는 command 종류와 세부 payload가 후속 navigation/control/scenario node와 함께 확정될 수 있기 때문이다.

현재 bridge의 책임은 "서버가 보낸 유효한 command envelope를 ROS2 내부로 전달"하는 것이다.

### `message_id` 처리

```python
message_id = message.get("message_id", "")
if not isinstance(message_id, str):
    message_id = ""
```

`message_id`는 있으면 보관하고, 없거나 문자열이 아니면 빈 문자열로 둔다.

반면 `command_id`는 필수다.

```text
message_id:
  메시지 envelope 식별자
  없어도 bridge 전달은 가능

command_id:
  명령 수행 결과와 매칭해야 하는 id
  반드시 필요
```

### `ServerCommand` 생성

```python
return ServerCommand(
    message_id=message_id,
    command_id=command_id,
    action=action,
    raw=message,
)
```

검증이 끝나면 `ServerCommand` 객체를 만들어 반환한다.

이 함수 덕분에 node callback 안에서는 복잡한 JSON 검증을 반복하지 않고, 파싱 결과만 보고 처리할 수 있다.

## `ServerCommandBridge(Node)` 코드리뷰

```python
class ServerCommandBridge(Node):
```

`ServerCommandBridge`는 ROS2 node class다.

`Node`를 상속하므로 아래 기능을 사용할 수 있다.

```text
declare_parameter()
get_parameter()
create_publisher()
get_logger()
destroy_node()
```

### `__init__` 실행 흐름

```python
def __init__(self) -> None:
    super().__init__("server_command_bridge")
```

`__init__`은 객체가 생성될 때 자동으로 실행된다.

`super().__init__("server_command_bridge")`는 ROS2 node 이름을 `server_command_bridge`로 등록한다.

초기화 전체 흐름은 다음과 같다.

```text
1. ROS2 node 이름 등록
2. parameter 선언
3. parameter 값 읽기
4. MQTT topic helper 생성
5. ROS2 publisher 생성
6. MQTT client 생성
7. MQTT message callback 등록
8. MQTT broker 연결
9. MQTT commands topic subscribe
10. 시작 로그 출력
```

### parameter 선언과 읽기

```python
self.declare_parameter("robot_id", os.getenv("ROBOT_ID", DEFAULT_ROBOT_ID))
self.declare_parameter(
    "command_topic", os.getenv("ROS_COMMAND_TOPIC", DEFAULT_COMMAND_TOPIC)
)
```

이 node는 두 가지 값을 parameter로 받는다.

| parameter | 의미 | 기본값 |
|---|---|---|
| `robot_id` | 어떤 로봇의 command topic을 구독할지 결정 | `turtle_small_001` |
| `command_topic` | ROS2 내부로 publish할 topic | `/commands` |

```python
self.robot_id = self._string_param("robot_id")
self.command_topic = self._string_param("command_topic")
```

선언한 parameter 값을 실제 Python 변수로 읽는다.

### MQTT topic helper

```python
self.topics = RobotTopics(self.robot_id)
```

Phase 1에서 만든 topic helper다.

이 node에서 사용하는 값은 `self.topics.commands`다.

```python
self.topics.commands
```

예:

```text
eco-turtle/robots/turtle_small_001/commands
```

### ROS2 publisher 생성

```python
self.command_pub = self.create_publisher(String, self.command_topic, 10)
```

ROS2 `/commands` topic으로 메시지를 보낼 publisher를 만든다.

| 인자 | 의미 |
|---|---|
| `String` | 메시지 타입 |
| `self.command_topic` | publish할 ROS2 topic |
| `10` | QoS queue depth |

`String` 메시지는 아래처럼 `data` 필드 하나를 가진다.

```yaml
data: "문자열"
```

### MQTT client 생성과 subscribe

```python
settings = MqttSettings.from_env(self.robot_id)
self.mqtt = EchoTurtleMqttClient(settings)
self.mqtt.set_message_callback(self._on_mqtt_message)
self.mqtt.connect()
self.mqtt.subscribe(self.topics.commands)
```

순서가 중요하다.

```text
1. MQTT 설정 읽기
2. MQTT client 생성
3. 메시지 callback 등록
4. broker 연결
5. commands topic subscribe
```

`set_message_callback()`을 `subscribe()`보다 먼저 호출하는 이유는 메시지가 도착했을 때 처리할 함수가 이미 준비되어 있어야 하기 때문이다.

```python
self._on_mqtt_message
```

여기서 괄호를 붙이지 않는다.

```python
self._on_mqtt_message
```

이것은 함수를 "전달"하는 것이다.

```python
self._on_mqtt_message()
```

이것은 함수를 "지금 실행"하는 것이다.

callback 등록에서는 지금 실행하는 것이 아니라, 나중에 메시지가 왔을 때 실행할 함수를 넘겨야 한다.

## MQTT callback: `_on_mqtt_message()`

```python
def _on_mqtt_message(self, _client, _userdata, msg) -> None:
```

paho MQTT가 메시지를 받으면 이 함수를 호출한다.

인자는 paho callback 규칙을 따른다.

| 인자 | 의미 |
|---|---|
| `_client` | paho client 객체 |
| `_userdata` | 사용자 데이터. 현재 사용하지 않음 |
| `msg` | 수신한 MQTT message |

`_client`, `_userdata`처럼 앞에 `_`를 붙인 것은 "인자는 받지만 현재 코드에서는 사용하지 않는다"는 표시다.

### bytes payload decode

```python
payload = msg.payload.decode("utf-8", errors="replace")
```

MQTT payload는 bytes로 들어온다.

예:

```text
b'{"type":"command"}'
```

JSON 파싱을 하려면 문자열이어야 하므로 `decode("utf-8")`로 바꾼다.

`errors="replace"`는 깨진 byte가 있어도 예외를 내지 않고 대체 문자로 바꾸라는 뜻이다.

명령 하나가 잘못 들어왔다고 bridge 전체가 죽지 않게 하기 위한 방어다.

### payload 검증

```python
command = parse_command_payload(payload)
if command is None:
    self.get_logger().warn(
        f"server command 무시: 유효한 command payload가 아님 topic={msg.topic}"
    )
    return
```

파싱 실패 시 경고 로그를 남기고 끝낸다.

`return`은 이 callback을 여기서 종료한다는 뜻이다.

즉 잘못된 payload는 ROS2 `/commands`로 나가지 않는다.

### ROS2 String 메시지 publish

```python
ros_msg = String()
ros_msg.data = command.ros_payload
self.command_pub.publish(ros_msg)
```

ROS2 `String` 메시지 객체를 만들고, `data` 필드에 command JSON 문자열을 넣은 뒤 publish한다.

이 순간 `/commands`를 구독하는 다른 ROS2 node가 메시지를 받을 수 있다.

```text
server_command_bridge
  -> /commands
  -> command consumer
```

### 수신 로그

```python
self.get_logger().info(
    "server command 수신: "
    f"command_id={command.command_id} action={command.action} "
    f"-> {self.command_topic}"
)
```

어떤 명령을 받았고 어느 ROS2 topic으로 넘겼는지 로그로 남긴다.

디버깅할 때 이 로그가 보이면 MQTT 수신과 ROS2 publish callback까지는 동작한 것이다.

## 종료 처리

```python
def destroy_node(self) -> bool:
    try:
        self.mqtt.disconnect()
    finally:
        return super().destroy_node()
```

node가 종료될 때 MQTT 연결을 먼저 끊고, ROS2 node 자원을 정리한다.

`finally`는 MQTT disconnect 중 문제가 생겨도 ROS2 node 정리는 실행되게 한다.

## `main()` 실행 흐름

```python
def main() -> int:
    rclpy.init()
    try:
        node = ServerCommandBridge()
    except Exception as e:
        print(f"[server_command_bridge] 시작 실패: {e}", file=sys.stderr)
        rclpy.try_shutdown()
        return 1

    try:
        rclpy.spin(node)
    except KeyboardInterrupt:
        pass
    finally:
        if "node" in locals():
            node.destroy_node()
        rclpy.try_shutdown()
    return 0
```

`ros2 run trashbot_mqtt_bridge server_command_bridge`를 실행하면 이 `main()` 함수가 실행된다.

흐름:

```text
main()
  -> rclpy.init()
  -> ServerCommandBridge() 생성
       -> __init__ 실행
       -> MQTT 연결
       -> commands topic subscribe
  -> rclpy.spin(node)
       -> node 프로세스 유지
       -> MQTT callback 처리 가능
  -> Ctrl+C 또는 오류로 종료
  -> destroy_node()
  -> rclpy.try_shutdown()
```

`except Exception as e`는 시작 단계에서 MQTT broker 연결 실패, paho import 실패 같은 문제를 사용자에게 보여주기 위한 처리다.

`if "node" in locals()`는 node 생성이 성공했을 때만 `destroy_node()`를 호출하기 위한 방어 코드다.

## launch 파일 코드리뷰

파일:

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/launch/server_command_bridge.launch.py
```

역할:

```text
server_command_bridge node를 어떤 parameter로 실행할지 정의
```

### `LaunchConfiguration`

```python
robot_id = LaunchConfiguration("robot_id")
command_topic = LaunchConfiguration("command_topic")
```

launch 실행 시 결정되는 값을 참조하기 위한 이름표다.

### `DeclareLaunchArgument`

```python
DeclareLaunchArgument(
    "robot_id",
    default_value=os.getenv("ROBOT_ID", "turtle_small_001"),
)
```

`robot_id` launch argument를 선언한다.

실행 시 직접 넘길 수 있다.

```bash
ros2 launch trashbot_mqtt_bridge server_command_bridge.launch.py \
  robot_id:=turtle_small_001
```

넘기지 않으면 환경변수 `ROBOT_ID`를 보고, 그것도 없으면 `turtle_small_001`을 쓴다.

```python
DeclareLaunchArgument(
    "command_topic",
    default_value=os.getenv("ROS_COMMAND_TOPIC", "/commands"),
)
```

ROS2로 publish할 command topic을 정한다.

기본값은 `/commands`다.

필요하면 테스트용으로 바꿀 수 있다.

```bash
ros2 launch trashbot_mqtt_bridge server_command_bridge.launch.py \
  command_topic:=/debug/commands
```

### `Node(...)`

```python
Node(
    package="trashbot_mqtt_bridge",
    executable="server_command_bridge",
    name="server_command_bridge",
    output="screen",
    parameters=[{
        "robot_id": robot_id,
        "command_topic": command_topic,
    }],
)
```

이 부분이 실제 node 실행 action이다.

| 항목 | 의미 |
|---|---|
| `package` | 실행할 ROS2 패키지 |
| `executable` | `setup.py`에 등록된 실행 이름 |
| `name` | ROS graph에 표시될 node 이름 |
| `output="screen"` | 로그를 터미널에 출력 |
| `parameters` | node 코드의 `declare_parameter()`로 전달할 값 |

흐름:

```text
ros2 launch ...
  -> launch argument 값 결정
  -> Node(parameters=[...])
  -> server_command_bridge.py
  -> self.declare_parameter(...)
  -> self.get_parameter(...)
```

## 왜 아직 `command_result`를 보내지 않는가?

API 계약에는 `command_result`가 있다.

```text
서버 command
  -> 로봇 수행
  -> command_result 보고
```

하지만 Phase 4의 `server_command_bridge`는 명령을 실제로 수행하지 않는다.

이 node가 아는 것은 여기까지다.

```text
MQTT command를 받았다.
ROS2 /commands로 전달했다.
```

아직 모르는 것은 이것이다.

```text
로봇이 실제로 배회를 시작했는가?
쓰레기 위치로 이동했는가?
청소 동작이 성공했는가?
정지 명령이 완료되었는가?
```

그래서 여기서 `command_result.success=true`를 보내면 의미가 섞인다.

```text
전달 성공:
  bridge가 /commands로 publish함

수행 성공:
  navigation/control/scenario node가 실제 동작을 완료함
```

`command_result`는 실제 명령을 처리하는 consumer가 생긴 뒤 붙이는 것이 맞다.

## 테스트 흐름

Phase 4 테스트는 세 터미널로 보면 이해하기 쉽다.

먼저 `command`와 `/commands`를 구분해야 한다.

```text
command:
  서버가 로봇에게 보내는 명령 메시지 타입/내용

/commands:
  Jetson 내부 ROS2 노드들이 명령을 주고받기 위해 쓰는 topic 이름
```

예를 들어 MQTT payload 안의 `command`는 이런 뜻이다.

```json
{
  "type": "command",
  "data": {
    "action": "START_PATROL"
  }
}
```

```text
이 메시지는 서버가 로봇에게 보내는 명령이다.
```

반면 `/commands`는 로봇 내부 게시판 같은 ROS2 topic이다.

```text
server_command_bridge:
  MQTT 우편함에서 command 메시지를 꺼냄
  -> ROS2 /commands 게시판에 붙임
```

`ros2 topic echo /commands`는 이 게시판을 보는 테스트용 도구다. 로봇을 실행하는 노드가 아니라, `/commands`에 무엇이 올라오는지 터미널에 보여준다.

| 터미널 | 실행하는 것 | 의미 |
|---|---|---|
| 1 | `server_command_bridge` | 실제 bridge node. MQTT command를 받아 ROS2 `/commands`로 publish |
| 2 | `ros2 topic echo /commands` | 테스트용 ROS2 구독 CLI. `/commands` 메시지를 화면에 출력 |
| 3 | `mosquitto_pub` | 테스트용 서버 역할. MQTT command를 broker에 publish |

테스트 흐름은 아래처럼 보면 된다.

```text
mosquitto_pub
  -> Docker mosquitto broker
  -> server_command_bridge
  -> /commands
  -> ros2 topic echo /commands
```

따라서 bridge를 먼저 실행한 뒤 `/commands`를 echo하는 순서가 이해하기 쉽다.

### 터미널 1: bridge 실행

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

이 노드가 떠야 `/commands` publisher가 생긴다.

### 터미널 2: ROS2 `/commands` 구독

```bash
source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic echo /commands
```

만약 bridge 실행 전에 echo를 먼저 실행하면 아래 메시지가 나올 수 있다.

```text
WARNING: topic [/commands] does not appear to be published yet
Could not determine the type for the passed topic
```

이건 `/commands` publisher가 아직 없어서 ROS2가 메시지 타입을 알 수 없다는 뜻이다.

타입을 직접 명시하면 publisher가 아직 없어도 대기할 수 있다.

```bash
ros2 topic echo /commands std_msgs/msg/String
```

### 터미널 3: MQTT command publish

```bash
docker exec dev-mqtt mosquitto_pub \
  -t 'eco-turtle/robots/turtle_small_001/commands' \
  -m '{"message_id":"msg_20260517_000301","type":"command","command_id":"cmd_0001","timestamp":"2026-05-17T10:30:05+09:00","data":{"action":"START_PATROL"}}'
```

기대 결과:

```text
server_command_bridge 로그:
  server command 수신: command_id=cmd_0001 action=START_PATROL -> /commands

ros2 topic echo /commands:
  data: '{"message_id":"msg_20260517_000301","type":"command",...}'
```

## Docker 권한 영구 반영 트러블슈팅

Docker 권한을 설정했는데도 아래 오류가 날 수 있다.

```text
permission denied while trying to connect to the docker API at unix:///var/run/docker.sock
```

이때는 Docker 설치 문제가 아니라 현재 로그인 세션에 `docker` 그룹이 반영되지 않은 문제일 수 있다.

확인 명령:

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

이 상태는 계정 설정에는 `ssafy`가 `docker` 그룹에 들어가 있지만, 현재 세션에는 아직 반영되지 않은 것이다.

```text
getent group docker:
  시스템 계정 DB 기준

id -nG:
  현재 터미널 세션 기준
```

영구 반영 명령:

```bash
sudo usermod -aG docker $USER
```

현재 터미널에서 바로 반영:

```bash
newgrp docker
```

가장 확실한 방법은 재부팅이다.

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

재부팅 후에는 dev broker container가 꺼져 있을 수 있다.

```bash
docker ps -a
```
dev-mqtt가 있으면:

```bash
docker start dev-mqtt
docker ps
```

없으면 다시 생성:
```bash
docker run -d --name dev-mqtt -p 1883:1883 eclipse-mosquitto:2.0 \
  sh -c 'printf "listener 1883\nallow_anonymous true\n" > /mosquitto/config/mosquitto.conf && mosquitto -c /mosquitto/config/mosquitto.conf'
```

켜졌는지 확인:
```bash
docker ps
```

정상 상태는 이런 느낌:
```bash
dev-mqtt   Up ...   0.0.0.0:1883->1883/tcp
```

## Phase 4에서 기억할 핵심

```text
MQTT publish:
  내가 topic에 메시지를 보냄

MQTT subscribe:
  topic을 구독해두고 메시지가 오면 callback이 호출됨

ROS2 publish:
  ROS2 topic으로 메시지를 보냄

server_command_bridge:
  MQTT subscribe callback 안에서 ROS2 publish를 수행하는 bridge
```

한 줄로 요약하면:

```text
Phase 4는 백엔드 command JSON을 Jetson 내부 ROS2 /commands topic으로 넣어주는 입구를 만든 단계다.
```
