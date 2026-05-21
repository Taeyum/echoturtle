# Phase 1: MQTT Bridge 패키지 골격

날짜: 2026-05-16  
범위: Jetson ROS2 workspace  
패키지: `trashbot_mqtt_bridge`

## 목표

`edge/jetson/ai/docs/api`에 정의된 백엔드 MQTT 계약을 Jetson ROS2 파이프라인에 붙이기 위한 공통 골격을 만든다.

Phase 1의 목표는 실제 publish 노드까지 완성하는 것이 아니라, 다음 작업들이 재사용할 수 있는 기반을 분리하는 것이다.

- MQTT dev/prod 연결 설정
- MQTT topic builder
- 공통 message envelope builder
- 9클래스 쓰레기 타입 매핑
- `trashbot_perception`과 MQTT 책임 분리

## 배경

현재 Jetson 내부에서는 ROS2 topic으로 데이터가 흐른다.

```text
RealSense image/depth
  -> YOLO 3D detector
  -> /detected_objects
  -> map 좌표 변환
  -> /detected_objects_map
  -> N프레임 aggregation
  -> /confirmed_trash
```

하지만 백엔드는 ROS2 topic을 직접 구독하지 않는다. 백엔드는 MQTT broker를 통해 JSON payload를 받는다. 따라서 Jetson에는 ROS2 메시지를 MQTT 메시지로 바꿔주는 bridge가 필요하다.

```text
ROS2 Detection3DArray
  -> MQTT bridge
  -> backend JSON envelope
  -> MQTT topic publish
```

Phase 1은 이 bridge를 만들기 위한 공통 부품을 준비하는 단계다.

## MQTT 기본 개념

MQTT는 publish/subscribe 방식의 메시지 프로토콜이다.

| 용어 | 의미 |
|---|---|
| broker | 메시지를 중계하는 MQTT 서버 |
| mosquitto | MQTT broker 역할을 하는 서버 프로그램 이름 |
| Docker mosquitto | Docker 컨테이너 안에서 실행하는 로컬 테스트용 mosquitto broker |
| publisher | 특정 topic에 메시지를 보내는 쪽. Jetson이 여기에 해당 |
| subscriber | topic을 구독해서 메시지를 받는 쪽. 백엔드 서버가 여기에 해당 |
| topic | 메시지 경로. 예: `eco-turtle/robots/turtle_small_001/events` |
| payload | topic으로 보내는 실제 JSON 데이터 |
| QoS | 전달 보장 수준. 현재 계약은 QoS=1 사용 |

Jetson은 백엔드 REST API를 직접 호출하지 않고, broker에 publish한다.

```text
Jetson
  -> publish(topic, payload)
  -> MQTT broker
  -> backend subscriber
```

백엔드는 아래처럼 여러 로봇의 이벤트를 한 번에 구독할 수 있다.

```text
eco-turtle/robots/+/events
```

`+`는 MQTT wildcard로, 어떤 `robot_id`든 매칭한다.

## dev/prod 연결 방식

개발 단계와 운영 단계는 broker만 다르고 코드는 같은 구조를 사용한다.

### dev

```text
Jetson
  -> localhost:1883
  -> Docker mosquitto
```

특징:

- 평문 MQTT
- TLS 없음
- 운영 비밀번호 없음
- 백엔드에 영향 없음
- `mosquitto_sub`로 메시지를 바로 확인 가능

`Docker mosquitto`는 Jetson 내부에서 Docker로 띄운 테스트용 MQTT 서버다. 실제 백엔드와 연결되지 않는다. Jetson 코드가 올바른 topic과 payload를 publish하는지 확인하기 위한 로컬 broker다.

### prod

```text
Jetson
  -> echoturtle.kr:8883
  -> TLS MQTT broker
  -> backend
```

특징:

- TLS 사용
- `iot-server` 계정 사용
- 비밀번호는 `IOT_MQTT_PASSWORD` 환경변수로만 주입
- 최종 통합 시점에만 테스트

`echoturtle.kr`은 운영 환경의 실제 MQTT broker 주소다. Jetson은 이 주소로 MQTT 연결을 맺고, 백엔드는 이 broker에 들어온 메시지를 subscribe한다.

이 전환은 코드 수정이 아니라 환경변수로 처리한다.

| 구분 | 접속 대상 | 의미 |
|---|---|---|
| dev | `localhost:1883` | Jetson 내부 Docker mosquitto 테스트 broker |
| prod | `echoturtle.kr:8883` | 백엔드/인프라팀이 준비한 실제 운영 MQTT broker |

| 포트 | 의미 |
|---|---|
| `1883` | 암호화 없는 일반 MQTT. 로컬 dev 테스트용 |
| `8883` | TLS 암호화 MQTT. 운영 broker용 |

### 참고: TLS란?

TLS는 네트워크 통신을 암호화하고 상대 서버를 확인하기 위한 보안 방식이다. 웹에서 `https://`가 HTTP에 TLS를 얹은 보안 연결인 것처럼, MQTT도 TLS를 얹어 운영 broker와 안전하게 통신할 수 있다.

```text
평문 MQTT:
Jetson -> 메시지 내용이 그대로 보일 수 있음 -> broker

MQTT over TLS:
Jetson -> 암호화된 메시지 -> broker
```

운영에서 TLS를 쓰는 이유:

- MQTT 비밀번호가 네트워크 중간에서 노출되지 않게 한다.
- 쓰레기 탐지, 로봇 상태 같은 payload가 중간에서 읽히지 않게 한다.
- Jetson이 진짜 `echoturtle.kr` 서버에 붙는지 인증서로 확인한다.

따라서 dev에서는 단순한 `1883` 평문 MQTT를 쓰고, prod에서는 `8883` TLS MQTT를 쓴다.

## 설계 결정

MQTT 관련 코드는 `trashbot_perception` 안에 두지 않고 별도 ROS2 패키지로 분리한다.

```text
trashbot_perception
  - RealSense
  - YOLO
  - depth 기반 3D 좌표 계산
  - map 좌표 변환
  - N프레임 aggregation
  - /confirmed_trash publish

trashbot_mqtt_bridge
  - MQTT client
  - topic routing
  - backend JSON envelope
  - /confirmed_trash -> trash_detected 변환
  - heartbeat/status
  - command subscribe
  - command_result/error_report
```

이렇게 분리한 이유는 MQTT/API 계약이 perception만의 책임이 아니기 때문이다. 이후 `robot_status`, `command`, `manual_control`, `trash_status_update`는 localization, navigation, control 영역과도 연결된다.

실무적으로도 sensor/perception 패키지와 backend integration 패키지는 분리하는 편이 유지보수에 유리하다. perception은 로봇 내부의 인식 결과를 안정적으로 만들고, MQTT bridge는 그 결과를 외부 시스템이 이해하는 계약으로 변환한다.

## 생성한 패키지

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/
├── package.xml
├── setup.py
├── setup.cfg
├── resource/trashbot_mqtt_bridge
├── launch/
│   └── .gitkeep
├── test/
│   ├── test_copyright.py
│   ├── test_flake8.py
│   └── test_pep257.py
└── trashbot_mqtt_bridge/
    ├── __init__.py
    ├── mqtt_client.py
    ├── mqtt_messages.py
    └── mqtt_topics.py
```

## 구현 파일

### `mqtt_topics.py`

백엔드 문서의 MQTT topic 구조를 코드로 만든다.

```text
eco-turtle/robots/{robot_id}/status
eco-turtle/robots/{robot_id}/events
eco-turtle/robots/{robot_id}/errors
eco-turtle/robots/{robot_id}/commands
eco-turtle/robots/{robot_id}/manual-control
eco-turtle/bins/{bin_id}/status
eco-turtle/bins/{bin_id}/events
```

주요 클래스:

```python
RobotTopics(robot_id)
BinTopics(bin_id)
```

예를 들어 `robot_id=turtle_small_001`이면 다음 값을 만든다.

```python
RobotTopics("turtle_small_001").events
# eco-turtle/robots/turtle_small_001/events

RobotTopics("turtle_small_001").status
# eco-turtle/robots/turtle_small_001/status
```

topic 문자열을 코드 곳곳에서 직접 이어붙이면 오타가 나기 쉽다. 이 helper를 쓰면 topic 규칙을 한 곳에서 관리할 수 있다.

### `mqtt_messages.py`

백엔드 message schema의 공통 envelope를 생성한다.

공통 필드:

```json
{
  "message_id": "msg_YYYYMMDD_xxxxxx",
  "type": "...",
  "robot_id": "...",
  "robot_name": "...",
  "timestamp": "2026-05-16T00:00:00+09:00",
  "data": {}
}
```

포함 기능:

- KST ISO timestamp 생성
- 로컬 unique `message_id` 생성
- robot envelope 생성
- bin envelope 생성
- `heartbeat` payload 생성
- `trash_detected` payload 생성
- 9클래스 `trash_type` 매핑
- `cleaning_method` 매핑

이 파일이 필요한 이유는 모든 MQTT payload가 같은 envelope 구조를 가져야 하기 때문이다.

예를 들어 heartbeat와 trash_detected는 `data` 내용은 다르지만 바깥 구조는 같다.

```json
{
  "message_id": "...",
  "type": "...",
  "robot_id": "...",
  "robot_name": "...",
  "timestamp": "...",
  "data": {}
}
```

이 구조를 각 노드가 직접 만들면 필드 누락이나 timestamp 형식 차이가 생긴다. `mqtt_messages.py`는 이 부분을 공통화한다.

### `mqtt_client.py`

`paho-mqtt` 기반의 작은 wrapper다.

포함 기능:

- 환경변수 기반 dev/prod 전환
- TLS 설정
- QoS 기본값 1
- reconnect delay 설정
- JSON publish
- topic subscribe

환경변수:

| 변수 | dev 예시 | prod 기본값 |
|---|---|---|
| `MQTT_HOST` | `localhost` | `echoturtle.kr` |
| `MQTT_PORT` | `1883` | `8883` |
| `MQTT_USE_TLS` | `false` | `true` |
| `MQTT_USERNAME` | 비워도 됨 | `iot-server` |
| `IOT_MQTT_PASSWORD` | 없음 | Mattermost로 받은 값 |
| `MQTT_CLIENT_ID` | 선택 | `jetson-{robot_id}` |
| `MQTT_QOS` | `1` | `1` |

이 wrapper가 직접 담당하는 것은 "어디에 어떻게 연결할지"와 "JSON을 어떤 옵션으로 보낼지"다.

직접 `paho-mqtt`를 노드마다 사용하지 않는 이유:

- TLS 설정을 한 곳에서 관리한다.
- QoS 기본값을 한 곳에서 관리한다.
- reconnect 정책을 한 곳에서 관리한다.
- JSON 인코딩 옵션을 한 곳에서 관리한다.
- dev/prod 환경변수 규칙을 재사용한다.

특히 한글 `robot_name`이 들어가므로 `json.dumps(..., ensure_ascii=False)`가 필요하다.

## 9클래스 매핑

현재 모델은 `ai/configs/dataset/unified_9cls.yaml` 기준 9클래스를 사용한다.

| YOLO class | MQTT `trash_type` | `cleaning_method` |
|---|---|---|
| `cigarette` | `CIGARETTE_BUTT` | `SUCTION` |
| `bottle_cap` | `BOTTLE_CAP` | `SUCTION` |
| `plastic_bag` | `PLASTIC_BAG` | `PUSH` |
| `paper` | `PAPER` | `PUSH` |
| `plastic_bottle` | `PLASTIC_BOTTLE` | `PUSH` |
| `can` | `CAN` | `PUSH` |
| `plastic_container` | `PLASTIC_CONTAINER` | `PUSH` |
| `styrofoam` | `STYROFOAM` | `PUSH` |
| `glass_bottle` | `GLASS_BOTTLE` | `PUSH` |

`SUCTION`은 `cigarette`, `bottle_cap`에만 사용한다.

이 매핑은 YOLO 모델의 class name과 백엔드 API의 enum 값 사이를 연결한다.

예:

```text
YOLO output: cigarette
MQTT trash_type: CIGARETTE_BUTT
cleaning_method: SUCTION
```

```text
YOLO output: plastic_bottle
MQTT trash_type: PLASTIC_BOTTLE
cleaning_method: PUSH
```

즉 perception은 모델이 아는 이름을 출력하고, MQTT bridge는 백엔드가 아는 이름으로 바꿔 보낸다.

## 의존성

`package.xml`:

```xml
<exec_depend>rclpy</exec_depend>
<exec_depend>vision_msgs</exec_depend>
<exec_depend>python3-paho-mqtt</exec_depend>
```

`setup.py`:

```python
install_requires=['setuptools', 'paho-mqtt']
```

## 빌드 확인

실행 위치:

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws
```

빌드:

```bash
colcon build --symlink-install --packages-select trashbot_mqtt_bridge
```

확인 결과:

```text
Starting >>> trashbot_mqtt_bridge
Finished <<< trashbot_mqtt_bridge
Summary: 1 package finished
```

## Phase 1 검증 방법

Phase 1은 실제 MQTT broker로 publish하는 단계가 아니다. 이 단계의 검증 대상은 패키지 골격과 공통 모듈이다.

확인할 것:

```text
- ROS2 패키지로 빌드되는가
- Python import가 되는가
- backend topic 문자열을 올바르게 만드는가
- backend envelope payload를 올바르게 만드는가
- 9클래스 trash_type / cleaning_method 매핑이 맞는가
```

Docker mosquitto를 띄워 실제 MQTT publish를 확인하는 것은 Phase 2에서 진행한다.

### 1. ROS 패키지 빌드

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws

colcon build --symlink-install --packages-select trashbot_mqtt_bridge
```

성공 기준:

```text
Finished <<< trashbot_mqtt_bridge
Summary: 1 package finished
```

### 2. 환경 source

로컬 개발 PC:

```bash
source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
```

Jetson:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
```

### 3. Python import와 payload 생성 확인

```bash
python3 - <<'PY'
from trashbot_mqtt_bridge.mqtt_topics import RobotTopics
from trashbot_mqtt_bridge.mqtt_messages import heartbeat_payload
from trashbot_mqtt_bridge.mqtt_messages import trash_detected_payload

robot_id = "turtle_small_001"

print(RobotTopics(robot_id).events)
print(heartbeat_payload(robot_id, "작은 거북이", "IDLE"))
print(
    trash_detected_payload(
        robot_id,
        "작은 거북이",
        "plogging_test",
        "trash_1",
        "BOTTLE_CAP",
        0.9,
        {"x": 1.0, "y": 2.0, "z": 0.0},
    )
)
PY
```

확인할 값:

```text
eco-turtle/robots/turtle_small_001/events
"type": "heartbeat"
"type": "trash_detected"
"trash_type": "BOTTLE_CAP"
"cleaning_method": "SUCTION"
```

### 4. 문법 검사

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws

python3 -m py_compile \
  src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/mqtt_client.py \
  src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/mqtt_messages.py \
  src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/mqtt_topics.py
```

에러 없이 종료되면 통과다.



## Phase 1 완료 기준

- `trashbot_mqtt_bridge` 패키지가 생성되어 있다.
- MQTT 공통 모듈이 perception 패키지와 분리되어 있다.
- topic builder가 백엔드 topic 규칙을 따른다.
- message builder가 공통 envelope를 생성한다.
- 9클래스 `trash_type`과 `cleaning_method` 매핑이 반영되어 있다.
- `colcon build --packages-select trashbot_mqtt_bridge`가 성공한다.

## Phase 2 예정

다음 Phase에서는 실제 ROS topic과 MQTT publish를 연결한다.

목표:

```text
/confirmed_trash
  -> trashbot_mqtt_bridge
  -> eco-turtle/robots/{robot_id}/events
  -> trash_detected payload
```

예상 작업:

- `trash_event_bridge.py` 노드 추가
- `/confirmed_trash` 구독
- `TRASH_TYPE:trash_id` 파싱
- `trash_detected` payload 생성
- dev Docker mosquitto로 publish 확인
- `setup.py` console script 등록
- launch 파일 추가

Phase 2가 끝나면 백엔드는 실제 로봇이 확정한 쓰레기 이벤트를 받을 수 있다. 이때도 백엔드 운영 broker에 바로 붙기보다 dev Docker mosquitto에서 topic과 payload를 먼저 확인한다.

## 참고 문서

- `edge/jetson/ai/docs/api/messages/message_schema.md`
- `edge/jetson/ai/docs/api/transport/mqtt_topics.md`
- `edge/jetson/ai/docs/api/states/trash_state.md`
- `edge/jetson/ai/docs/api/scenarios/plogging_scenario_contract.md`
- `edge/jetson/ai/docs/JETSON_MQTT_HANDOFF.md`
- `edge/jetson/ai/docs/mqtt_api_implementation_plan.md`
