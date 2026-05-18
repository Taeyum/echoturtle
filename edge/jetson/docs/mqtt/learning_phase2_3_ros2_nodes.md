# Learning: Phase 2 and Phase 3 ROS2 Nodes

날짜: 2026-05-17  
대상: ROS2 Python node와 launch 파일을 처음 보는 개발자  
범위: `trash_event_bridge.py`, `robot_status_publisher.py`, launch 파일, `setup.py`

## Phase 2와 Phase 3는 무엇을 만든 단계인가?

Phase 2와 Phase 3는 실제로 실행되는 ROS2 node를 만든 단계다.

```text
Phase 2:
  trash_event_bridge.py
  ROS2 topic 입력 -> MQTT event 출력

Phase 3:
  robot_status_publisher.py
  timer -> MQTT status 출력
```

둘 다 Phase 1에서 만든 공통 모듈을 사용한다.

```text
mqtt_client.py
mqtt_topics.py
mqtt_messages.py
```

## 파일별 역할

| 파일 | 역할 |
|---|---|
| node 파일 | 실제 동작 로직. subscribe, timer, MQTT publish 처리 |
| launch 파일 | node를 어떤 parameter로 실행할지 정의 |
| setup.py | `ros2 run` 명령으로 실행할 수 있게 등록 |
| package.xml | ROS2 패키지 의존성 선언 |

실행 관점에서 보면 아래 흐름이다.

```text
ros2 run trashbot_mqtt_bridge robot_status_publisher
  -> setup.py console_scripts 확인
  -> robot_status_publisher.py의 main() 실행
  -> rclpy.init()
  -> Node 객체 생성
  -> rclpy.spin(node)
  -> timer/subscription callback 동작
```

## ROS2 Python node 공통 구조 코드리뷰

Phase 2, Phase 3 node는 모두 아래 구조를 따른다.

```python
import rclpy
from rclpy.node import Node
```

`rclpy`는 ROS2 Python 라이브러리다. `Node`는 ROS2 node 클래스를 만들기 위한 부모 클래스다.

```python
class RobotStatusPublisher(Node):
    def __init__(self) -> None:
        super().__init__("robot_status_publisher")
```

`RobotStatusPublisher`는 ROS2 node 클래스다.

`class RobotStatusPublisher(Node)`는 `Node`를 상속한다는 뜻이다. 상속을 하면 ROS2 node 기능, 예를 들어 parameter, timer, subscription, logger를 사용할 수 있다.

`super().__init__("robot_status_publisher")`는 부모 클래스인 `Node`를 초기화한다. 문자열은 ROS graph에 표시되는 node 이름이다.

```python
def main() -> int:
    rclpy.init()
    ...
    rclpy.spin(node)
```

`main()`은 `ros2 run`으로 실행될 진입점이다.

`rclpy.init()`은 ROS2 Python 환경을 초기화한다. node를 만들기 전에 호출한다.

`rclpy.spin(node)`는 node를 계속 실행 상태로 둔다. 이 함수가 실행 중이어야 timer callback과 subscription callback이 호출된다.

```python
except KeyboardInterrupt:
    pass
```

터미널에서 `Ctrl+C`로 종료했을 때 예외를 조용히 처리한다.

```python
finally:
    if "node" in locals():
        node.destroy_node()
    rclpy.try_shutdown()
```

종료할 때 node와 ROS2 context를 정리한다. `finally`는 에러가 나든 정상 종료하든 마지막에 실행되는 블록이다.

## Phase 2: `trash_event_bridge.py`

파일:

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/trash_event_bridge.py
```

역할:

```text
/confirmed_trash
  -> trash_event_bridge
  -> eco-turtle/robots/{robot_id}/events
  -> trash_detected
```

### 코드리뷰: 상수와 데이터 객체

```python
INPUT_TOPIC = "/confirmed_trash"
DEFAULT_ROBOT_ID = "turtle_small_001"
DEFAULT_ROBOT_NAME = "작은 거북이"
DEFAULT_PLOGGING_ID = "plogging_dev_001"
```

자주 쓰는 값과 기본값을 상수로 둔다. 코드 중간에 문자열을 직접 반복해서 쓰는 것보다 안전하다.

```python
@dataclass(frozen=True)
class ConfirmedTrash:
    trash_type: str
    trash_id: str
    confidence: float
    x: float
    y: float
    z: float
```

`ConfirmedTrash`는 `/confirmed_trash` 메시지에서 꺼낸 정보를 담는 데이터 객체다.

`@dataclass`는 `__init__` 같은 기본 코드를 자동으로 만들어준다.

`frozen=True`는 한 번 만든 뒤 값을 바꾸지 못하게 한다. 파싱 결과는 중간에 바뀌면 안 되므로 불변으로 둔다.

```python
@property
def position(self) -> dict[str, float]:
    return {"x": self.x, "y": self.y, "z": self.z}
```

MQTT payload에 넣기 쉬운 dictionary 형태로 위치를 반환한다.

`@property` 덕분에 아래처럼 속성처럼 읽는다.

```python
confirmed.position
```

### 코드리뷰: detection 파싱

```python
def parse_confirmed_detection(det: Detection3D) -> Optional[ConfirmedTrash]:
```

`Detection3D` 하나를 받아 `ConfirmedTrash`로 바꾸는 함수다.

`Optional[ConfirmedTrash]`는 성공하면 `ConfirmedTrash`, 실패하면 `None`을 반환한다는 뜻이다.

```python
if not det.results:
    return None
```

결과가 없는 detection은 처리할 수 없으므로 `None`을 반환한다.

```python
hyp = det.results[0].hypothesis
```

첫 번째 hypothesis를 사용한다. 현재 `trash_aggregator`가 확정 쓰레기 정보를 첫 번째 hypothesis에 넣는다는 계약을 따른다.

```python
if ":" not in hyp.class_id:
    return None
```

`class_id`는 `TRASH_TYPE:trash_id` 형식이어야 한다. `:`가 없으면 파싱할 수 없으므로 무시한다.

```python
trash_type, trash_id = hyp.class_id.split(":", 1)
```

`split(":", 1)`은 `:` 기준으로 한 번만 나눈다.

예:

```text
BOTTLE_CAP:trash_001
  -> BOTTLE_CAP
  -> trash_001
```

```python
if not trash_type or not trash_id:
    return None
```

둘 중 하나라도 비어 있으면 잘못된 값이다.

```python
pos = det.bbox.center.position
return ConfirmedTrash(
    trash_type=trash_type,
    trash_id=trash_id,
    confidence=float(hyp.score),
    x=float(pos.x),
    y=float(pos.y),
    z=float(pos.z),
)
```

ROS2 메시지에서 위치와 confidence를 꺼내 `ConfirmedTrash` 객체로 만든다.

`float(...)`는 숫자 타입을 명확히 맞추기 위한 변환이다.

### 코드리뷰: node 초기화

```python
class TrashEventBridge(Node):
    def __init__(self) -> None:
        super().__init__("trash_event_bridge")
```

ROS2 node 이름은 `trash_event_bridge`다.

```python
self.declare_parameter("robot_id", os.getenv("ROBOT_ID", DEFAULT_ROBOT_ID))
```

ROS parameter를 선언한다. 기본값은 환경변수 `ROBOT_ID`에서 읽고, 없으면 코드 기본값을 쓴다.

우선순위는 아래처럼 이해하면 된다.

```text
launch/CLI parameter
  -> 환경변수
  -> 코드 기본값
```

```python
self.robot_id = self._string_param("robot_id")
```

선언한 parameter 값을 읽어 node 내부 변수로 저장한다.

```python
self.topics = RobotTopics(self.robot_id)
```

Phase 1의 topic helper를 만든다. 이 node는 나중에 `self.topics.events`를 사용한다.

```python
self.published_trash_ids: set[str] = set()
```

이미 MQTT로 보낸 `trash_id`를 기억하는 set이다. `set`은 중복을 허용하지 않는 자료구조다.

```python
settings = MqttSettings.from_env(self.robot_id)
self.mqtt = EchoTurtleMqttClient(settings)
self.mqtt.connect()
```

MQTT 설정을 환경변수에서 읽고 broker에 연결한다.

```python
self.sub = self.create_subscription(
    Detection3DArray, INPUT_TOPIC, self._on_confirmed_trash, 10
)
```

ROS2 subscription을 만든다.

| 인자 | 의미 |
|---|---|
| `Detection3DArray` | 메시지 타입 |
| `INPUT_TOPIC` | `/confirmed_trash` |
| `self._on_confirmed_trash` | 메시지가 올 때 실행할 callback |
| `10` | QoS queue depth |

### 코드리뷰: subscription callback

```python
def _on_confirmed_trash(self, msg: Detection3DArray) -> None:
    for det in msg.detections:
```

`/confirmed_trash` 메시지가 들어올 때 호출된다. 메시지 안의 detection들을 하나씩 처리한다.

```python
confirmed = parse_confirmed_detection(det)
if confirmed is None:
    self.get_logger().warn(...)
    continue
```

파싱 실패 시 경고 로그를 남기고 다음 detection으로 넘어간다.

`continue`는 반복문의 다음 순서로 넘어가라는 뜻이다.

```python
if confirmed.trash_id in self.published_trash_ids:
    self.get_logger().debug(...)
    continue
```

이미 보낸 쓰레기 id면 중복 publish하지 않는다.

```python
payload = trash_detected_payload(...)
```

Phase 1의 payload builder를 사용해 백엔드 schema에 맞는 JSON dictionary를 만든다.

```python
mid = self.mqtt.publish_json(self.topics.events, payload)
```

MQTT `events` topic으로 publish한다. `mid`는 MQTT publish message id다.

```python
self.published_trash_ids.add(confirmed.trash_id)
```

publish 성공 후 해당 id를 기록한다.

## Phase 3: `robot_status_publisher.py`

파일:

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/robot_status_publisher.py
```

역할:

```text
timer
  -> heartbeat / robot_status
  -> eco-turtle/robots/{robot_id}/status
```

Phase 3는 ROS2 topic 입력을 기다리지 않는다. node가 켜지면 timer가 돌고, 정해진 주기마다 MQTT 메시지를 보낸다.

```text
node 시작
  -> MQTT broker 연결
  -> heartbeat timer 생성
  -> robot_status timer 생성
  -> rclpy.spin(node)
  -> timer callback이 반복 실행
```

### 클래스 바깥: 기본값과 상태 목록

`robot_status_publisher.py`의 위쪽에는 class 안에 들어가지 않는 값들이 있다. 이런 값들은 node 객체마다 달라지는 값이 아니라, 파일 전체에서 공통으로 쓰는 기준값이다.

```python
DEFAULT_HEARTBEAT_INTERVAL_SEC = 1.0
DEFAULT_STATUS_INTERVAL_SEC = 5.0
DEFAULT_INITIAL_STATE = "IDLE"
```

기본 publish 주기다. heartbeat는 1초마다, robot_status는 5초마다 보낸다.

`DEFAULT_INITIAL_STATE`는 상태값이 비어 있거나 잘못 들어왔을 때 사용할 기본 상태다.

```python
ROBOT_STATES = {
    "INITIALIZING",
    "IDLE",
    ...
}
```

허용된 로봇 상태 목록이다. 잘못된 상태값이 백엔드로 나가지 않도록 검증할 때 사용한다.

여기서 `ROBOT_STATES`는 list가 아니라 set이다. Python에서 set은 중복을 허용하지 않고, 어떤 값이 포함되어 있는지 확인할 때 빠르다.

```python
if normalized not in ROBOT_STATES:
```

이런 검증을 자주 해야 하므로 상태 목록에는 set이 잘 맞는다.

### 먼저 클래스 선언부터 보기

```python
class RobotStatusPublisher(Node):
```

이 줄은 `RobotStatusPublisher`라는 Python class를 만든다는 뜻이다.

괄호 안의 `Node`는 이 class가 ROS2의 `Node` class를 상속한다는 뜻이다. 상속을 받으면 `RobotStatusPublisher` 안에서 아래 ROS2 기능을 사용할 수 있다.

```text
declare_parameter()
get_parameter()
create_timer()
get_logger()
destroy_node()
```

즉 `RobotStatusPublisher`는 그냥 Python 객체가 아니라, ROS2 graph 안에서 하나의 node로 동작하는 객체다.

```python
class RobotStatusPublisher(Node):
    def __init__(self) -> None:
        super().__init__("robot_status_publisher")
```

`__init__`은 객체가 만들어질 때 자동으로 실행되는 초기화 함수다.

`super().__init__("robot_status_publisher")`는 부모 class인 `Node`의 초기화 함수를 호출한다. 여기서 넘긴 문자열은 ROS2 node 이름이다.

```text
ROS2 node 이름:
  robot_status_publisher
```

이 이름은 로그, `ros2 node list`, launch 실행에서 보이는 node 이름으로 사용된다.

### `__init__` 안에서 일어나는 일

`RobotStatusPublisher`의 핵심 준비 작업은 거의 `__init__` 안에서 끝난다.

```text
1. ROS parameter 선언
2. parameter 값을 Python 변수로 읽기
3. MQTT topic helper 생성
4. MQTT broker 연결
5. ROS2 timer 생성
6. 시작 직후 heartbeat/status 한 번 publish
7. 시작 로그 출력
```

이 순서로 보면 코드가 덜 복잡하게 보인다.

### parameter 선언과 값 읽기

```python
self.declare_parameter("robot_id", os.getenv("ROBOT_ID", DEFAULT_ROBOT_ID))
self.declare_parameter("robot_name", os.getenv("ROBOT_NAME", DEFAULT_ROBOT_NAME))
self.declare_parameter("plogging_id", os.getenv("PLOGGING_ID", DEFAULT_PLOGGING_ID))
self.declare_parameter("initial_state", os.getenv("ROBOT_INITIAL_STATE", DEFAULT_INITIAL_STATE))
```

`declare_parameter()`는 ROS parameter를 선언한다.

parameter는 node를 실행할 때 바꿀 수 있는 설정값이다. 코드에 고정하지 않고 parameter로 빼두면 launch 파일이나 CLI에서 값을 바꿀 수 있다.

기본값은 `os.getenv()`로 환경변수에서 읽는다.

```python
os.getenv("ROBOT_ID", DEFAULT_ROBOT_ID)
```

이 뜻은 다음과 같다.

```text
ROBOT_ID 환경변수가 있으면 그 값을 사용
없으면 DEFAULT_ROBOT_ID 사용
```

즉 값 우선순위는 아래처럼 이해하면 된다.

```text
launch/CLI parameter
  -> 환경변수
  -> 코드 기본값
```

```python
self.declare_parameter(
    "heartbeat_interval_sec",
    float(os.getenv("HEARTBEAT_INTERVAL_SEC", DEFAULT_HEARTBEAT_INTERVAL_SEC)),
)
```

heartbeat 주기를 parameter로 선언한다.

환경변수는 문자열이므로 `float(...)`로 숫자로 바꾼다.

```bash
export HEARTBEAT_INTERVAL_SEC=1.0
```

이면 node 내부에서는 `1.0` 숫자로 사용된다.

```python
self.robot_id = self._string_param("robot_id")
self.robot_name = self._string_param("robot_name")
self.plogging_id = self._string_param("plogging_id")
self.state = self._normalize_state(self._string_param("initial_state"))
self.heartbeat_interval_sec = self._float_param("heartbeat_interval_sec")
self.status_interval_sec = self._float_param("status_interval_sec")
```

이 부분은 선언한 parameter 값을 실제 Python 변수로 읽어오는 단계다.

`self.robot_id`처럼 `self.`가 붙은 변수는 객체 안에 저장되는 값이다. 다른 method에서도 계속 사용할 수 있다.

```python
self.state = self._normalize_state(self._string_param("initial_state"))
```

초기 상태를 읽고 허용 상태 목록에 맞는지 검증한다.

### helper method: parameter 읽기

```python
def _string_param(self, name: str) -> str:
    return str(self.get_parameter(name).value)
```

`get_parameter(name)`은 ROS parameter 값을 가져온다.

`.value`는 parameter 안에 들어 있는 실제 값이다.

`str(...)`로 감싸는 이유는 이후 로직에서 문자열로 안전하게 다루기 위해서다.

```python
def _float_param(self, name: str) -> float:
    return float(self.get_parameter(name).value)
```

주기 값은 timer에 넘겨야 하므로 숫자여야 한다. 그래서 `float(...)`로 변환한다.

Python에서 method 이름 앞에 `_`를 붙이는 것은 "이 함수는 class 내부에서 쓰는 helper다"라는 관례다. 강제로 막는 기능은 아니지만, 외부에서 직접 호출하기보다는 내부용으로 보자는 신호다.

### helper method: 상태 검증

```python
def _normalize_state(self, state: str) -> str:
    normalized = state.strip().upper()
```

`strip()`은 앞뒤 공백을 제거한다. `upper()`는 대문자로 바꾼다.

```text
" idle " -> "IDLE"
```

```python
if normalized not in ROBOT_STATES:
    self.get_logger().warn(...)
    return DEFAULT_INITIAL_STATE
```

허용 상태 목록에 없으면 경고 로그를 남기고 기본값 `IDLE`로 대체한다.

이 함수가 있기 때문에 아래처럼 소문자나 공백이 섞여 들어와도 안정적으로 처리된다.

```text
" idle " -> "IDLE"
"patrolling" -> "PATROLLING"
```

하지만 목록에 없는 값이면 백엔드로 이상한 상태를 보내지 않고 `IDLE`로 되돌린다.

### MQTT topic과 client 준비

```python
self.topics = RobotTopics(self.robot_id)
```

Phase 1에서 만든 topic helper다.

이 node는 `status` topic으로 publish하므로 실제로는 아래 값이 중요하다.

```python
self.topics.status
```

예:

```text
eco-turtle/robots/turtle_small_001/status
```

```python
settings = MqttSettings.from_env(self.robot_id)
self.mqtt = EchoTurtleMqttClient(settings)
self.mqtt.connect()
```

MQTT 연결 설정을 환경변수에서 읽고, MQTT client를 만든 뒤 broker에 연결한다.

여기서 연결에 실패하면 node가 시작되지 않는다. 예를 들어 broker가 꺼져 있으면 `Connection refused`가 날 수 있다.

### timer 생성

```python
self.heartbeat_timer = self.create_timer(
    self.heartbeat_interval_sec,
    self._publish_heartbeat,
)
```

ROS2 timer를 만든다. `self.heartbeat_interval_sec`초마다 `_publish_heartbeat()`가 호출된다.

```python
self.status_timer = self.create_timer(
    self.status_interval_sec,
    self._publish_robot_status,
)
```

robot status publish용 timer다.

timer callback은 직접 while loop를 돌려 호출하지 않는다. `rclpy.spin(node)`가 실행 중일 때 ROS2가 자동으로 호출한다.

```python
self._publish_heartbeat()
self._publish_robot_status()
```

timer 첫 실행을 기다리지 않고 node 시작 직후 한 번 즉시 publish한다. 이렇게 하면 백엔드가 로봇 온라인 상태를 더 빨리 볼 수 있다.

```python
self.get_logger().info(
    "robot_status_publisher 시작: "
    f"{self.topics.status} "
    f"(state={self.state}, heartbeat={self.heartbeat_interval_sec:.1f}s, "
    f"status={self.status_interval_sec:.1f}s, "
    f"mqtt={settings.host}:{settings.port}, tls={settings.use_tls})"
)
```

시작 로그를 남긴다. 이 로그를 보면 node가 어떤 MQTT topic으로 publish하는지, 현재 state가 무엇인지, heartbeat/status 주기가 몇 초인지 확인할 수 있다.

`:.1f`는 f-string 안에서 숫자를 소수점 한 자리로 표시하라는 뜻이다.

### property: 기본 position/orientation

```python
@property
def position(self) -> dict[str, float]:
    return {"x": 0.0, "y": 0.0, "z": 0.0}
```

현재 Phase 3는 실제 `/odometry/local`을 아직 구독하지 않으므로 기본 위치를 반환한다.

나중에 위치 연동을 하면 이 부분은 `self.current_position`을 반환하도록 바꿀 수 있다.

```python
@property
def orientation(self) -> dict[str, float]:
    return {"yaw": 0.0}
```

현재 방향도 기본값이다. 실제 odometry를 붙이면 quaternion에서 yaw를 계산해 넣는다.

`@property`가 붙어 있기 때문에 함수처럼 호출하지 않고 속성처럼 읽는다.

```python
self.position
self.orientation
```

만약 `@property`가 없었다면 아래처럼 호출해야 한다.

```python
self.position()
self.orientation()
```

여기서는 payload를 만들 때 "현재 위치값"처럼 읽히게 하려고 property를 사용했다.

### publish method: heartbeat

```python
def _publish_heartbeat(self) -> None:
    payload = heartbeat_payload(
        robot_id=self.robot_id,
        robot_name=self.robot_name,
        state=self.state,
        plogging_id=self.plogging_id,
    )
```

Phase 1의 `heartbeat_payload()`를 호출해 payload dictionary를 만든다.

```python
mid = self.mqtt.publish_json(self.topics.status, payload)
```

MQTT `status` topic으로 publish한다.

```python
self.get_logger().debug(f"heartbeat publish: state={self.state} mid={mid}")
```

debug 로그를 남긴다. f-string으로 state와 mid를 문자열에 넣는다.

heartbeat는 가벼운 생존 신호다. 백엔드 입장에서는 이 메시지가 계속 들어오면 "로봇이 살아 있고 통신 중"이라고 판단할 수 있다.

### publish method: robot_status

```python
payload = robot_status_payload(
    robot_id=self.robot_id,
    robot_name=self.robot_name,
    state=self.state,
    plogging_id=self.plogging_id,
    battery_percent=None,
    position=self.position,
    orientation=self.orientation,
)
```

robot status payload를 만든다.

`battery_percent=None`은 아직 배터리 topic을 붙이지 않았다는 뜻이다. JSON으로 publish되면 `null`이 된다.

```python
position=self.position
orientation=self.orientation
```

현재는 기본값이지만, 나중에 odometry 연동 시 실제 값으로 바뀔 자리다.

robot_status는 heartbeat보다 더 자세한 상태 보고다.

```text
heartbeat:
  살아 있음, 현재 state 중심

robot_status:
  state + battery + position + orientation 등 상세 상태
```

그래서 heartbeat는 1초처럼 짧게 보내고, robot_status는 5초처럼 조금 덜 자주 보내도 된다.

### 종료 처리: MQTT 연결 정리

```python
def destroy_node(self) -> bool:
    try:
        self.mqtt.disconnect()
    finally:
        return super().destroy_node()
```

node가 종료될 때 MQTT 연결을 먼저 끊고, 그 다음 ROS2 node 정리를 부모 class에 맡긴다.

`super().destroy_node()`는 부모인 `Node`의 종료 처리다. timer, ROS graph 등록 같은 ROS2 내부 자원을 정리한다.

`finally`는 `self.mqtt.disconnect()` 중에 문제가 생겨도 ROS2 node 정리는 실행되게 만드는 블록이다.

이 method가 없더라도 프로세스가 종료되면 연결은 결국 끊기지만, 명시적으로 정리해두면 종료 흐름이 더 예측 가능하다.

### `main()`에서 class가 실행되는 방식

```python
def main() -> int:
    rclpy.init()
    try:
        node = RobotStatusPublisher()
    except Exception as e:
        print(f"[robot_status_publisher] 시작 실패: {e}", file=sys.stderr)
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

`ros2 run trashbot_mqtt_bridge robot_status_publisher`를 실행하면 `setup.py`에 등록된 entry point를 따라 이 `main()` 함수가 실행된다.

```text
main()
  -> rclpy.init()
  -> RobotStatusPublisher() 객체 생성
       -> __init__ 실행
       -> MQTT 연결
       -> timer 생성
       -> 시작 직후 heartbeat/status publish
  -> rclpy.spin(node)
       -> timer callback 반복 실행
  -> Ctrl+C 또는 오류로 종료
  -> destroy_node()
  -> rclpy.try_shutdown()
```

여기서 중요한 점은 `RobotStatusPublisher()` 객체를 만드는 순간 `__init__` 안의 준비 작업이 실행된다는 것이다. 하지만 timer callback이 계속 반복 실행되려면 `rclpy.spin(node)`가 살아 있어야 한다.

`except Exception as e`는 node 생성 중 MQTT 연결 실패, import 실패 같은 시작 오류를 잡아 사용자에게 메시지를 보여주기 위한 처리다.

`if "node" in locals()`는 node 객체가 만들어진 경우에만 `destroy_node()`를 호출하겠다는 방어 코드다. 예를 들어 MQTT 연결 실패로 `RobotStatusPublisher()` 생성 자체가 실패하면 `node` 변수가 없을 수 있다.

## launch 파일 코드리뷰

launch 파일은 node의 내부 로직을 구현하는 파일이 아니다. 어떤 node를 어떤 parameter로 실행할지 정하는 실행 설정 파일이다.

```text
node 파일:
  실제 동작 로직

launch 파일:
  실행할 node와 실행 옵션 정의
```

예를 들어 Phase 3 node를 직접 실행하면 아래처럼 환경변수와 명령어를 직접 챙겨야 한다.

```bash
ros2 run trashbot_mqtt_bridge robot_status_publisher
```

launch 파일을 쓰면 실행할 node, node 이름, parameter 기본값을 한 파일에 모아둘 수 있다.

```bash
ros2 launch trashbot_mqtt_bridge robot_status_publisher.launch.py
```

현재 MQTT bridge 패키지에는 launch 파일이 두 개 있다.

| launch 파일 | 실행하는 node | 역할 |
|---|---|---|
| `trash_event_bridge.launch.py` | `trash_event_bridge` | `/confirmed_trash`를 MQTT `trash_detected`로 변환 |
| `robot_status_publisher.launch.py` | `robot_status_publisher` | heartbeat와 robot_status를 주기 publish |

여기서는 더 많은 parameter를 가진 `robot_status_publisher.launch.py`를 기준으로 본다.

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/launch/robot_status_publisher.launch.py
```

### import 부분

```python
import os

from launch import LaunchDescription
from launch.actions import DeclareLaunchArgument
from launch.substitutions import LaunchConfiguration
from launch_ros.actions import Node
```

각 import의 역할은 다음과 같다.

| 코드 | 역할 |
|---|---|
| `os` | 환경변수에서 기본값 읽기 |
| `LaunchDescription` | launch가 실행할 작업 목록을 담는 객체 |
| `DeclareLaunchArgument` | launch 실행 시 받을 수 있는 인자 선언 |
| `LaunchConfiguration` | 선언된 launch argument 값을 참조 |
| `Node` | ROS2 node 실행 action |

여기서 `Node`는 `rclpy.node.Node`와 이름은 같지만 다른 것이다.

```text
rclpy.node.Node:
  Python node class를 만들 때 상속하는 부모 class

launch_ros.actions.Node:
  launch 파일에서 node 프로세스를 실행하는 action
```

### launch 파일의 시작점

```python
def generate_launch_description():
```

ROS2 launch 시스템은 launch 파일을 읽을 때 이 함수를 찾는다.

즉 이 함수가 launch 파일의 진입점이다.

```text
ros2 launch ...
  -> launch 파일 로드
  -> generate_launch_description() 호출
  -> LaunchDescription 반환
  -> 안에 들어 있는 action 실행
```

### `LaunchConfiguration`: 나중에 들어올 값을 가리키는 이름표

```python
robot_id = LaunchConfiguration("robot_id")
robot_name = LaunchConfiguration("robot_name")
plogging_id = LaunchConfiguration("plogging_id")
initial_state = LaunchConfiguration("initial_state")
heartbeat_interval_sec = LaunchConfiguration("heartbeat_interval_sec")
status_interval_sec = LaunchConfiguration("status_interval_sec")
```

`LaunchConfiguration("robot_id")`는 지금 당장 `robot_id` 값을 읽는 코드라기보다, launch 실행 시점의 `robot_id` 값을 참조하겠다는 표시다.

비유하면 이름표에 가깝다.

```text
robot_id = LaunchConfiguration("robot_id")
  -> 나중에 launch argument 중 robot_id 값을 여기에 넣어줘
```

그래서 아래처럼 `Node(parameters=[...])`에 넘길 수 있다.

```python
"robot_id": robot_id
```

### `LaunchDescription`: 실행할 작업 목록

```python
return LaunchDescription([
    ...,
])
```

`LaunchDescription`은 launch가 실행할 action들을 순서대로 담는 리스트다.

이 리스트 안에는 크게 두 종류가 들어 있다.

```text
1. DeclareLaunchArgument(...)
   실행 옵션 선언

2. Node(...)
   실제 node 실행
```

### `DeclareLaunchArgument`: launch 실행 옵션 선언

```python
DeclareLaunchArgument(
    "robot_id",
    default_value=os.getenv("ROBOT_ID", "turtle_small_001"),
)
```

이 코드는 `robot_id`라는 launch argument를 선언한다.

기본값은 환경변수 `ROBOT_ID`에서 읽고, 없으면 `"turtle_small_001"`을 쓴다.

```text
ROBOT_ID 환경변수 있음
  -> 그 값 사용

ROBOT_ID 환경변수 없음
  -> turtle_small_001 사용
```

실행 예:

```bash
ros2 launch trashbot_mqtt_bridge robot_status_publisher.launch.py \
  robot_id:=turtle_small_001
```

이렇게 실행하면 launch argument의 `robot_id` 값이 `turtle_small_001`로 들어간다.

실행할 때 값을 직접 넘기지 않으면 `default_value`가 사용된다.

```bash
ros2 launch trashbot_mqtt_bridge robot_status_publisher.launch.py
```

Phase 3 launch 파일은 아래 argument들을 선언한다.

| launch argument | 기본값 | node parameter로 전달 |
|---|---|---|
| `robot_id` | `ROBOT_ID` 또는 `turtle_small_001` | `robot_id` |
| `robot_name` | `ROBOT_NAME` 또는 `작은 거북이` | `robot_name` |
| `plogging_id` | `PLOGGING_ID` 또는 `plogging_dev_001` | `plogging_id` |
| `initial_state` | `ROBOT_INITIAL_STATE` 또는 `IDLE` | `initial_state` |
| `heartbeat_interval_sec` | `HEARTBEAT_INTERVAL_SEC` 또는 `1.0` | `heartbeat_interval_sec` |
| `status_interval_sec` | `ROBOT_STATUS_INTERVAL_SEC` 또는 `5.0` | `status_interval_sec` |

### `Node(...)`: 실제 ROS2 node 실행

```python
Node(
    package="trashbot_mqtt_bridge",
    executable="robot_status_publisher",
    name="robot_status_publisher",
    output="screen",
    parameters=[{
        "robot_id": robot_id,
        "robot_name": robot_name,
        "plogging_id": plogging_id,
        "initial_state": initial_state,
        "heartbeat_interval_sec": heartbeat_interval_sec,
        "status_interval_sec": status_interval_sec,
    }],
)
```

의미:

| 항목 | 의미 |
|---|---|
| `package` | 실행할 ROS2 패키지 |
| `executable` | `setup.py`에 등록된 실행 이름 |
| `name` | ROS graph에 표시될 node 이름 |
| `output="screen"` | 로그를 터미널에 출력 |
| `parameters` | node에 전달할 ROS parameter |

이 `Node(...)` action은 아래 명령을 launch 파일 안에서 대신 실행해주는 것과 비슷하게 볼 수 있다.

```bash
ros2 run trashbot_mqtt_bridge robot_status_publisher
```

다만 launch에서는 여기에 parameter까지 같이 넘긴다.

```text
launch argument
  -> LaunchConfiguration
  -> Node(parameters=[...])
  -> robot_status_publisher.py의 declare_parameter/get_parameter
```

예를 들어 아래처럼 실행하면:

```bash
ros2 launch trashbot_mqtt_bridge robot_status_publisher.launch.py \
  robot_id:=turtle_small_002 \
  initial_state:=PATROLLING \
  heartbeat_interval_sec:=1.0 \
  status_interval_sec:=5.0
```

node 안에서는 다음 값으로 읽힌다.

```python
self.robot_id = "turtle_small_002"
self.state = "PATROLLING"
self.heartbeat_interval_sec = 1.0
self.status_interval_sec = 5.0
```

### Phase 2 launch 파일은 더 단순하다

`trash_event_bridge.launch.py`도 구조는 같다. 다만 Phase 2 node는 timer 주기가 없기 때문에 argument가 적다.

```python
robot_id = LaunchConfiguration("robot_id")
robot_name = LaunchConfiguration("robot_name")
plogging_id = LaunchConfiguration("plogging_id")
```

```python
Node(
    package="trashbot_mqtt_bridge",
    executable="trash_event_bridge",
    name="trash_event_bridge",
    output="screen",
    parameters=[{
        "robot_id": robot_id,
        "robot_name": robot_name,
        "plogging_id": plogging_id,
    }],
)
```

Phase 2의 실행 흐름은 이렇게 보면 된다.

```text
ros2 launch trashbot_mqtt_bridge trash_event_bridge.launch.py
  -> robot_id/robot_name/plogging_id 값 결정
  -> trash_event_bridge node 실행
  -> node 안의 declare_parameter/get_parameter로 값 전달
  -> /confirmed_trash subscribe 시작
```

### launch와 환경변수의 관계

launch 파일은 환경변수를 직접 MQTT client에 전달하지 않는다. launch 파일에서 다루는 것은 ROS parameter다.

```text
launch 파일:
  robot_id, robot_name, plogging_id 같은 ROS parameter 전달

mqtt_client.py:
  MQTT_HOST, MQTT_PORT, MQTT_USE_TLS 같은 MQTT 환경변수 직접 읽기
```

그래서 실행 전에 아래 환경변수를 설정해두면:

```bash
export MQTT_HOST=localhost
export MQTT_PORT=1883
export MQTT_USE_TLS=false
```

이 값은 launch 파일을 거치지 않고 `MqttSettings.from_env()`에서 직접 읽힌다.

반면 아래 값들은 launch argument나 node parameter로도 넘길 수 있다.

```bash
ros2 launch trashbot_mqtt_bridge robot_status_publisher.launch.py \
  robot_id:=turtle_small_001 \
  robot_name:="작은 거북이" \
  plogging_id:=plogging_20260516_001
```

### launch 파일 읽는 순서

처음 launch 파일을 볼 때는 위에서 아래로 그냥 읽기보다 아래 순서로 보면 좋다.

```text
1. generate_launch_description() 찾기
2. LaunchConfiguration(...)으로 어떤 값들을 참조하는지 보기
3. DeclareLaunchArgument(...)로 각 값의 기본값 확인
4. Node(...)에서 어떤 패키지/실행파일을 실행하는지 보기
5. parameters=[...]가 node 코드의 declare_parameter와 어떻게 연결되는지 보기
```

## `setup.py` 코드리뷰

```python
entry_points={
    "console_scripts": [
        "trash_event_bridge = trashbot_mqtt_bridge.trash_event_bridge:main",
        "robot_status_publisher = trashbot_mqtt_bridge.robot_status_publisher:main",
    ],
}
```

왼쪽은 `ros2 run`에서 사용할 실행 이름이다.

```bash
ros2 run trashbot_mqtt_bridge trash_event_bridge
ros2 run trashbot_mqtt_bridge robot_status_publisher
```

오른쪽은 실제 Python 함수 위치다.

```text
trashbot_mqtt_bridge.trash_event_bridge:main
trashbot_mqtt_bridge.robot_status_publisher:main
```

즉 `ros2 run ... robot_status_publisher`를 입력하면 `robot_status_publisher.py`의 `main()` 함수가 실행된다.

## Phase 2와 Phase 3 비교

| 항목 | Phase 2 | Phase 3 |
|---|---|---|
| node | `trash_event_bridge` | `robot_status_publisher` |
| ROS2 방식 | subscription | timer |
| 입력 | `/confirmed_trash` | 없음 |
| MQTT topic | `events` | `status` |
| payload type | `trash_detected` | `heartbeat`, `robot_status` |
| callback | 메시지가 올 때 실행 | 시간이 되면 실행 |

## 추천 공부 순서

1. `robot_status_publisher.py`
   - timer 기반이라 가장 단순하다.
2. `trash_event_bridge.py`
   - subscription 기반이라 실제 ROS2 topic 입력 처리를 볼 수 있다.
3. launch 파일
   - parameter가 node로 어떻게 들어가는지 본다.
4. `setup.py`
   - `ros2 run`이 Python `main()`과 어떻게 연결되는지 본다.

## 한 줄 요약

```text
node 파일:
  실제 동작을 구현한다.

launch 파일:
  실행 옵션과 parameter를 정한다.

setup.py:
  ros2 run 실행 이름을 Python main 함수에 연결한다.
```
