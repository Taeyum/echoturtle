# Learning: Phase 1 MQTT Bridge Foundation

날짜: 2026-05-17  
대상: MQTT bridge 공통 모듈을 처음 보는 개발자  
범위: `mqtt_topics.py`, `mqtt_messages.py`, `mqtt_client.py`

## Phase 1을 먼저 이해해야 하는 이유

Phase 1은 실제 ROS2 node를 만든 단계가 아니다. Phase 2, Phase 3, 이후 Phase 4 node들이 공통으로 가져다 쓸 MQTT 기반 코드를 만든 단계다.

```text
Phase 1:
  MQTT topic 생성
  MQTT payload 생성
  MQTT broker 연결/publish

Phase 2:
  /confirmed_trash -> trash_detected

Phase 3:
  heartbeat / robot_status publish
```

즉 Phase 1은 "MQTT 도구 상자"다.

```text
trashbot_mqtt_bridge/
  mqtt_topics.py
  mqtt_messages.py
  mqtt_client.py
```

전체 사용 흐름은 아래와 같다.

```python
topics = RobotTopics(robot_id)
payload = trash_detected_payload(...)
mqtt.publish_json(topics.events, payload)
```

## `mqtt_topics.py`

파일:

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/mqtt_topics.py
```

역할:

```text
robot_id 또는 bin_id를 받아 백엔드 MQTT topic 문자열을 만든다.
```

예:

```python
RobotTopics("turtle_small_001").events
```

결과:

```text
eco-turtle/robots/turtle_small_001/events
```

### 코드리뷰

```python
"""MQTT topic helpers for the Eco Turtle backend contract."""
```

파일 맨 위의 문자열은 module docstring이다. 이 파일이 무엇을 하는 파일인지 짧게 설명한다.

```python
from dataclasses import dataclass
```

`dataclass`를 가져온다. topic helper처럼 값을 담는 작은 클래스를 만들 때 코드를 줄여준다.

```python
ROOT_TOPIC = "eco-turtle"
```

모든 MQTT topic의 공통 prefix다. topic이 전부 `eco-turtle/...`로 시작하므로 상수로 빼둔다. 이렇게 하면 나중에 prefix가 바뀌어도 한 곳만 수정하면 된다.

```python
@dataclass(frozen=True)
class RobotTopics:
    """Build robot-scoped MQTT topics from a robot id."""

    robot_id: str
```

`RobotTopics`는 로봇 하나에 대한 MQTT topic을 만들어주는 클래스다.

`@dataclass`를 쓰면 Python이 `__init__`를 자동으로 만들어준다. 그래서 아래처럼 바로 객체를 만들 수 있다.

```python
topics = RobotTopics("turtle_small_001")
```

`frozen=True`는 객체를 만든 뒤 값을 바꾸지 못하게 한다.

```python
topics.robot_id = "other"
# 에러
```

topic helper는 중간에 robot_id가 바뀌면 위험하므로 불변 객체로 둔 것이다.

`robot_id: str`은 type hint다. `robot_id`가 문자열이라는 뜻이다. 실행을 강제로 막지는 않지만, 읽는 사람이 데이터 모양을 이해하기 쉽다.

```python
@property
def status(self) -> str:
    return f"{ROOT_TOPIC}/robots/{self.robot_id}/status"
```

`status` topic을 만든다.

`@property`는 메서드를 속성처럼 읽게 해주는 문법이다.

```python
topics.status
```

아래처럼 호출하지 않는다.

```python
topics.status()
```

`f"{...}"`는 f-string이다. 문자열 안에 변수 값을 넣을 수 있다.

```python
f"{ROOT_TOPIC}/robots/{self.robot_id}/status"
```

`ROOT_TOPIC="eco-turtle"`, `robot_id="turtle_small_001"`이면 결과는 아래와 같다.

```text
eco-turtle/robots/turtle_small_001/status
```

```python
@property
def events(self) -> str:
    return f"{ROOT_TOPIC}/robots/{self.robot_id}/events"
```

Phase 2의 `trash_event_bridge`가 사용하는 topic이다.

```text
eco-turtle/robots/{robot_id}/events
```

여기로 `trash_detected`, `trash_status_update`, `command_result` 같은 이벤트성 payload가 나간다.

```python
@property
def errors(self) -> str:
    return f"{ROOT_TOPIC}/robots/{self.robot_id}/errors"
```

로봇 오류 보고용 topic이다. 이후 `error_report`를 붙일 때 사용한다.

```python
@property
def commands(self) -> str:
    return f"{ROOT_TOPIC}/robots/{self.robot_id}/commands"
```

서버가 로봇에게 명령을 보낼 때 사용할 topic이다. Phase 4 command bridge에서 중요해진다.

```python
@property
def manual_control(self) -> str:
    return f"{ROOT_TOPIC}/robots/{self.robot_id}/manual-control"
```

수동조종 입력용 topic이다. 일반 명령과 구분해서 빠른 조작 입력을 받을 수 있게 분리되어 있다.

```python
@dataclass(frozen=True)
class BinTopics:
    """Build bin-scoped MQTT topics from a bin id."""

    bin_id: str
```

쓰레기통 장치용 topic helper다. 로봇과 쓰레기통은 MQTT topic 구조가 다르므로 별도 클래스로 분리했다.

```python
@property
def status(self) -> str:
    return f"{ROOT_TOPIC}/bins/{self.bin_id}/status"

@property
def events(self) -> str:
    return f"{ROOT_TOPIC}/bins/{self.bin_id}/events"
```

쓰레기통 상태와 이벤트 topic을 만든다.

### 이 파일이 Phase 2/3에서 어떻게 쓰이나?

Phase 2:

```python
self.topics = RobotTopics(self.robot_id)
self.mqtt.publish_json(self.topics.events, payload)
```

Phase 3:

```python
self.topics = RobotTopics(self.robot_id)
self.mqtt.publish_json(self.topics.status, payload)
```

즉 node는 topic 문자열을 직접 만들지 않고, `RobotTopics`에게 맡긴다.

## `mqtt_messages.py`

파일:

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/mqtt_messages.py
```

역할:

```text
백엔드 message schema에 맞는 JSON payload를 만든다.
```

MQTT payload는 최종적으로 JSON 문자열로 나가지만, Python 코드에서는 먼저 dictionary로 만든다.

### 코드리뷰

```python
from __future__ import annotations
```

type hint를 더 유연하게 쓰기 위한 설정이다. 예를 들어 `str | None` 같은 타입 표기를 안정적으로 사용할 수 있게 한다.

```python
import uuid
from datetime import datetime, timedelta, timezone
from typing import Any, Dict
```

`uuid`는 고유 id를 만들 때 쓴다. `datetime`, `timezone`은 timestamp를 만들 때 쓴다. `Any`, `Dict`는 type hint에 사용한다.

```python
KST = timezone(timedelta(hours=9))
```

한국 시간대다. 백엔드 payload의 timestamp를 KST ISO 형식으로 만들기 위해 사용한다.

```python
TRASH_TYPE_BY_YOLO_CLASS = {
    "cigarette": "CIGARETTE_BUTT",
    "bottle_cap": "BOTTLE_CAP",
    ...
}
```

YOLO class 이름을 백엔드 API의 쓰레기 타입 코드로 바꾸는 매핑이다.

Python dictionary는 key-value 구조다.

```text
key: "cigarette"
value: "CIGARETTE_BUTT"
```

```python
CLEANING_METHOD_BY_TRASH_TYPE = {
    "CIGARETTE_BUTT": "SUCTION",
    "BOTTLE_CAP": "SUCTION",
    "PLASTIC_BOTTLE": "PUSH",
    ...
}
```

쓰레기 타입에 따라 처리 방식을 정한다. 현재 정책은 담배꽁초와 병뚜껑만 `SUCTION`, 나머지는 `PUSH`다.

```python
UNKNOWN_TRASH_TYPE = "UNKNOWN_TRASH"
UNKNOWN_CLEANING_METHOD = "UNKNOWN"
```

알 수 없는 class가 들어왔을 때 사용할 기본값이다. 예상하지 못한 값 때문에 node가 바로 죽지 않게 하는 방어값이다.

```python
def now_iso() -> str:
    """Return the current KST time in the backend-required ISO format."""

    return datetime.now(KST).isoformat(timespec="seconds")
```

현재 시각을 KST ISO 문자열로 반환한다.

`-> str`은 반환값이 문자열이라는 type hint다.

예상 결과:

```text
2026-05-17T14:30:10+09:00
```

```python
def new_message_id() -> str:
    """Return a locally unique message id."""

    date_str = datetime.now(KST).strftime("%Y%m%d")
    return f"msg_{date_str}_{uuid.uuid4().hex[:6]}"
```

MQTT message id를 만든다.

`strftime("%Y%m%d")`는 날짜를 `20260517` 같은 문자열로 바꾼다.

`uuid.uuid4().hex[:6]`는 랜덤 uuid에서 앞 6글자만 사용한다.

예:

```text
msg_20260517_ab12cd
```

```python
def robot_envelope(
    message_type: str,
    robot_id: str,
    robot_name: str,
    data: Dict[str, Any],
) -> Dict[str, Any]:
```

로봇이 보내는 모든 MQTT payload의 공통 envelope를 만든다.

`data: Dict[str, Any]`는 `data`가 dictionary이고, 값 타입은 여러 가지가 될 수 있다는 뜻이다.

```python
return {
    "message_id": new_message_id(),
    "type": message_type,
    "robot_id": robot_id,
    "robot_name": robot_name,
    "timestamp": now_iso(),
    "data": data,
}
```

백엔드 message schema의 공통 필드를 만든다. 각 메시지는 `data`만 다르고 나머지 envelope 구조는 같다.

```python
def bin_envelope(
    message_type: str,
    bin_id: str,
    data: Dict[str, Any],
) -> Dict[str, Any]:
```

쓰레기통이 보내는 payload용 envelope다. 로봇은 `robot_id`, 쓰레기통은 `bin_id`를 사용하므로 분리했다.

```python
def trash_type_from_yolo(yolo_class: str) -> str:
    return TRASH_TYPE_BY_YOLO_CLASS.get(yolo_class, UNKNOWN_TRASH_TYPE)
```

YOLO class를 API trash type으로 바꾼다.

`.get(key, default)`는 dictionary에서 key를 찾고, 없으면 default를 반환한다.

```python
TRASH_TYPE_BY_YOLO_CLASS.get("cigarette", UNKNOWN_TRASH_TYPE)
# "CIGARETTE_BUTT"

TRASH_TYPE_BY_YOLO_CLASS.get("unknown", UNKNOWN_TRASH_TYPE)
# "UNKNOWN_TRASH"
```

```python
def cleaning_method_for(trash_type: str) -> str:
    return CLEANING_METHOD_BY_TRASH_TYPE.get(
        trash_type, UNKNOWN_CLEANING_METHOD
    )
```

쓰레기 타입에 맞는 처리 방식을 반환한다. 모르는 타입이면 `UNKNOWN`을 반환한다.

```python
def heartbeat_payload(
    robot_id: str,
    robot_name: str,
    state: str,
    plogging_id: str | None = None,
) -> Dict[str, Any]:
```

Phase 3 heartbeat payload를 만든다.

`str | None`은 문자열이거나 `None`일 수 있다는 뜻이다. `plogging_id`는 선택값이다.

```python
data: Dict[str, Any] = {"state": state}
if plogging_id:
    data["plogging_id"] = plogging_id
```

먼저 `state`만 넣고, `plogging_id`가 있으면 추가한다. `if plogging_id:`는 빈 문자열이나 `None`이면 실행되지 않는다.

```python
return robot_envelope(
    "heartbeat",
    robot_id,
    robot_name,
    data,
)
```

공통 envelope에 `type="heartbeat"`로 감싸서 반환한다.

```python
def robot_status_payload(...):
    return robot_envelope(
        "robot_status",
        robot_id,
        robot_name,
        {
            "state": state,
            "plogging_id": plogging_id,
            "battery_percent": battery_percent,
            "position": position,
            "orientation": orientation,
        },
    )
```

Phase 3 robot status payload를 만든다. 위치, 자세, 배터리 snapshot을 `data` 안에 넣는다.

```python
def trash_detected_payload(...):
    return robot_envelope(
        "trash_detected",
        robot_id,
        robot_name,
        {
            "trash_id": trash_id,
            "plogging_id": plogging_id,
            "trash_type": trash_type,
            "cleaning_method": cleaning_method_for(trash_type),
            "confidence": confidence,
            "position": position,
        },
    )
```

Phase 2 trash detected payload를 만든다. `cleaning_method_for(trash_type)`를 호출해서 쓰레기 타입에 맞는 처리 방식도 같이 넣는다.

## `mqtt_client.py`

파일:

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/mqtt_client.py
```

역할:

```text
MQTT broker에 연결하고 JSON payload를 publish/subscribe한다.
```

### 코드리뷰

```python
import json
import os
import ssl
from dataclasses import dataclass
from typing import Any, Dict, Optional
```

`json`은 Python dictionary를 JSON 문자열로 바꿀 때 쓴다. `os`는 환경변수를 읽을 때 쓴다. `ssl`은 TLS 설정에 쓴다.

```python
@dataclass(frozen=True)
class MqttSettings:
    host: str = "echoturtle.kr"
    port: int = 8883
    use_tls: bool = True
    username: str = "iot-server"
    password: str = ""
    client_id: str = "jetson-turtle_small_001"
    keepalive: int = 60
    qos: int = 1
```

MQTT 연결 설정을 담는 클래스다.

운영 기본값은 `echoturtle.kr:8883`, TLS 사용이다. 개발할 때는 환경변수로 `localhost:1883`, TLS off로 바꾼다.

```python
@classmethod
def from_env(cls, robot_id: str) -> "MqttSettings":
```

환경변수에서 설정을 읽어 `MqttSettings` 객체를 만드는 class method다.

`@classmethod`는 객체가 아니라 클래스 자체에 붙어서 실행되는 메서드를 만들 때 쓰는 데코레이터다.

일반 메서드는 첫 번째 인자로 `self`를 받는다. `self`는 이미 만들어진 객체다.

```python
settings = MqttSettings()
settings.some_method()
```

반면 class method는 첫 번째 인자로 `cls`를 받는다.

```python
MqttSettings.from_env("turtle_small_001")
```

여기서 `cls`는 현재 클래스인 `MqttSettings`를 의미한다. 그래서 `return cls(...)`는 `return MqttSettings(...)`와 비슷하다.

이런 메서드는 보통 "대체 생성자"로 사용한다. 직접 모든 값을 넣어 객체를 만들 수도 있지만:

```python
settings = MqttSettings(
    host="localhost",
    port=1883,
    use_tls=False,
)
```

`from_env()`를 쓰면 환경변수를 읽어서 객체를 만들어준다.

```python
settings = MqttSettings.from_env("turtle_small_001")
```

즉 이 코드에서 `@classmethod`를 쓴 이유는 객체를 만든 뒤 설정을 채우는 것이 아니라, "환경변수 기반으로 설정 객체를 생성하는 함수"를 클래스에 붙여두기 위해서다.

```python
host=os.getenv("MQTT_HOST", "echoturtle.kr")
```

`os.getenv("환경변수", "기본값")`은 환경변수를 읽고, 없으면 기본값을 쓴다.

```bash
export MQTT_HOST=localhost
```

이면 `host`는 `localhost`가 된다. 환경변수가 없으면 `echoturtle.kr`이 된다.

```python
use_tls=os.getenv("MQTT_USE_TLS", "true").lower() == "true"
```

환경변수는 문자열이므로 `"true"`인지 비교해서 boolean으로 바꾼다.

```text
"true" -> True
"false" -> False
```

```python
class EchoTurtleMqttClient:
    """Paho MQTT wrapper with the project defaults baked in."""
```

프로젝트용 MQTT client wrapper다. 내부에서는 `paho-mqtt`를 사용하지만, node들은 이 wrapper만 사용한다.

```python
def __init__(self, settings: MqttSettings) -> None:
    self.settings = settings
    self._client = self._build_client()
    self._connected = False
```

객체를 만들 때 설정을 저장하고 실제 paho client를 만든다.

이름 앞의 `_`는 "외부에서 직접 쓰기보다 내부용으로 보자"는 Python 관례다.

```python
@property
def connected(self) -> bool:
    return self._connected
```

현재 연결 상태를 읽을 수 있게 한다.

```python
def connect(self) -> None:
    self._client.connect(
        self.settings.host,
        self.settings.port,
        keepalive=self.settings.keepalive,
    )
    self._client.loop_start()
```

MQTT broker에 연결한다. `loop_start()`는 MQTT 네트워크 처리를 백그라운드 thread로 돌린다. 이걸 해야 publish ack, reconnect 같은 MQTT 내부 처리가 진행된다.

```python
def disconnect(self) -> None:
    self._client.loop_stop()
    self._client.disconnect()
    self._connected = False
```

node 종료 시 MQTT loop와 연결을 정리한다.

```python
def publish_json(
    self,
    topic: str,
    payload: Dict[str, Any],
    qos: Optional[int] = None,
) -> int:
```

Python dictionary payload를 MQTT로 publish한다.

`Optional[int]`는 `int` 또는 `None`이라는 뜻이다. `qos`를 넘기지 않으면 기본 QoS를 쓴다.

```python
msg = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
```

dictionary를 JSON 문자열로 바꾼다.

`ensure_ascii=False`는 한글이 `\uC791...`처럼 깨져 보이지 않고 그대로 나오게 한다.

`separators=(",", ":")`는 불필요한 공백을 줄여 payload를 조금 더 작게 만든다.

```python
result = self._client.publish(
    topic,
    msg,
    qos=self.settings.qos if qos is None else qos,
    retain=False,
)
```

MQTT publish를 수행한다.

`self.settings.qos if qos is None else qos`는 조건 표현식이다.

```text
qos가 None이면 기본값 사용
qos가 주어졌으면 그 값 사용
```

`retain=False`는 broker가 마지막 메시지를 retained message로 저장하지 않게 한다.

```python
return int(result.mid)
```

publish message id를 반환한다. 로그에서 publish 요청을 추적할 때 쓸 수 있다.

```python
def subscribe(self, topic: str, qos: Optional[int] = None) -> None:
```

MQTT topic을 구독한다. Phase 4에서 서버 command를 받을 때 사용할 예정이다.

```python
try:
    import paho.mqtt.client as mqtt
except ImportError as exc:
    raise RuntimeError(...) from exc
```

이 부분은 `_build_client()` 안에 있다.

```python
def _build_client(self):
```

`_build_client()`는 실제 MQTT client 객체를 만들고, 프로젝트에 필요한 설정을 입히는 함수다.

역할을 나누면 다음과 같다.

```text
_build_client()
  paho-mqtt import
  paho client 생성 요청
  username/password 설정
  TLS 설정
  reconnect 설정
  on_connect/on_disconnect callback 연결

_make_paho_client()
  설치된 paho-mqtt 버전에 맞는 Client 객체 생성
```

`try / except`는 에러가 날 수 있는 코드를 감싼다. `paho-mqtt`가 없으면 `ImportError`가 나는데, 이때 사용자에게 설치가 필요하다는 메시지를 보여주기 위해 `RuntimeError`로 바꿔 던진다.

```python
client = self._make_paho_client(mqtt)
```

`_build_client()`는 paho client를 직접 만들지 않고 `_make_paho_client()`에 맡긴다. 이유는 설치된 `paho-mqtt` 버전에 따라 `Client(...)` 생성 방식이 조금 다를 수 있기 때문이다.

```python
if self.settings.username and self.settings.password:
    client.username_pw_set(
        self.settings.username, self.settings.password
    )
elif self.settings.username:
    client.username_pw_set(self.settings.username)
```

MQTT 인증 정보를 설정한다.

로컬 dev broker는 `allow_anonymous true`라서 보통 username/password를 비워둔다. 운영 broker는 username/password를 사용한다.

```python
if self.settings.use_tls:
    client.tls_set(tls_version=ssl.PROTOCOL_TLSv1_2)
```

TLS를 사용할 때 암호화 연결을 설정한다. dev에서는 `MQTT_USE_TLS=false`, prod에서는 기본값 `true`를 사용한다.

```python
client.reconnect_delay_set(min_delay=1, max_delay=120)
client.on_connect = self._on_connect
client.on_disconnect = self._on_disconnect
```

재연결 지연과 연결/해제 callback을 설정한다.

```python
return client
```

모든 설정이 끝난 paho client를 반환한다. 이 반환값이 `__init__`에서 `self._client`에 저장된다.

```python
self._client = self._build_client()
```

### `_make_paho_client()` 코드리뷰

```python
def _make_paho_client(self, mqtt):
```

이 함수는 `paho.mqtt.client` 모듈을 받아 실제 `mqtt.Client(...)` 객체를 만든다.

`mqtt`는 아래 import 결과다.

```python
import paho.mqtt.client as mqtt
```

먼저 최신 paho-mqtt 방식으로 client 생성을 시도한다.

```python
try:
    return mqtt.Client(
        callback_api_version=mqtt.CallbackAPIVersion.VERSION2,
        client_id=self.settings.client_id,
        protocol=mqtt.MQTTv5,
    )
```

여기서 중요한 값은 다음과 같다.

| 값 | 의미 |
|---|---|
| `callback_api_version=mqtt.CallbackAPIVersion.VERSION2` | paho-mqtt 2.x의 callback 인자 형식을 사용 |
| `client_id=self.settings.client_id` | broker에 접속할 MQTT client id |
| `protocol=mqtt.MQTTv5` | MQTT v5 프로토콜 사용 |

하지만 Jetson이나 다른 개발 환경에는 오래된 paho-mqtt가 설치되어 있을 수 있다. 오래된 버전에는 `CallbackAPIVersion`이 없어서 `AttributeError`가 난다.

```python
except AttributeError:
    return mqtt.Client(
        client_id=self.settings.client_id,
        protocol=mqtt.MQTTv311,
    )
```

그래서 `AttributeError`가 나면 구버전 방식으로 다시 client를 만든다. 이때는 MQTT v3.1.1 프로토콜을 사용한다.

```text
paho-mqtt 최신 버전:
  MQTTv5 + Callback API VERSION2

paho-mqtt 구버전:
  MQTTv311 fallback
```

즉 `_make_paho_client()`는 paho-mqtt 버전 차이 때문에 MQTT client 생성이 실패하지 않도록 하는 호환성 함수다.

```python
def _on_connect(self, _client, _userdata, _flags, reason_code, *_args):
    self._connected = int(reason_code) == 0
```

MQTT 연결 성공 여부를 저장한다. `reason_code`가 0이면 성공이다.

`*_args`는 추가 인자를 모두 받아 무시하겠다는 뜻이다. paho 버전에 따라 callback 인자 개수가 달라질 수 있어 이렇게 열어둔다.

## Phase 1을 읽는 순서

1. `mqtt_topics.py`
   - topic 문자열이 어떻게 만들어지는지 본다.
2. `mqtt_messages.py`
   - JSON payload가 어떻게 만들어지는지 본다.
3. `mqtt_client.py`
   - payload가 실제 MQTT broker로 어떻게 나가는지 본다.

## 한 줄 요약

```text
mqtt_topics.py:
  어디로 보낼지 정한다.

mqtt_messages.py:
  무엇을 보낼지 만든다.

mqtt_client.py:
  실제로 보낸다.
```
