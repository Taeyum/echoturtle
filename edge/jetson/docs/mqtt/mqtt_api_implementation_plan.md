# MQTT API 구현 계획

## 1. 목적

이 문서는 `edge/jetson/ai/docs/api`에 정의된 메시지, 토픽, 상태, 시나리오 계약을 Jetson ROS2 파이프라인에 단계적으로 구현하기 위한 개발 계획이다.

1차 목표는 쓰레기 탐지 결과를 백엔드 MQTT 브로커로 안정적으로 전달하는 것이다. 이후 로봇 상태 보고, 서버 명령 수신, 쓰레기 처리 상태 전이, 플로깅 시나리오 전체 흐름으로 확장한다.

## 2. 참조 문서

| 문서 | 용도 |
|---|---|
| `api/messages/message_schema.md` | MQTT payload 공통 envelope, 메시지별 필수 필드 |
| `api/transport/mqtt_topics.md` | MQTT 토픽 구조와 publish/subscribe 방향 |
| `api/states/robot_state.md` | 로봇 대표 상태 |
| `api/states/trash_state.md` | 쓰레기 상태, 쓰레기 종류, 청소 방식 |
| `api/transitions/state_transition_events.md` | 로봇/쓰레기 상태 전이 계기 |
| `api/scenarios/plogging_scenario_contract.md` | 플로깅 데모 시나리오에서 엣지가 맡는 흐름 |
| `JETSON_MQTT_HANDOFF.md` | dev/prod MQTT 연결 방식, Docker mosquitto, TLS 운영 설정 |

## 3. MQTT 통신 구조

개발 단계에서는 Jetson 안에서 Docker 기반 mosquitto 브로커를 띄우고 `localhost:1883` 평문 MQTT로 검증한다. 운영 단계에서는 `echoturtle.kr:8883` TLS 브로커에 접속한다.

```text
dev:
Jetson ROS2 node
  -> MQTT bridge
  -> localhost:1883
  -> Docker mosquitto

prod:
Jetson ROS2 node
  -> MQTT bridge
  -> echoturtle.kr:8883 TLS
  -> Backend subscriber
```

코드는 환경변수로 dev/prod를 전환한다.

| 환경변수 | 설명 |
|---|---|
| `MQTT_HOST` | dev: `localhost`, prod 기본값: `echoturtle.kr` |
| `MQTT_PORT` | dev: `1883`, prod 기본값: `8883` |
| `MQTT_USE_TLS` | dev: `false`, prod: `true` |
| `MQTT_USERNAME` | prod 기본값: `iot-server` |
| `IOT_MQTT_PASSWORD` | prod MQTT 비밀번호. Git에 저장하지 않음 |
| `ROBOT_ID` | 예: `turtle_small_001` |
| `ROBOT_NAME` | 예: `작은 거북이` |
| `PLOGGING_ID` | 현재 플로깅 id. 1차 구현에서는 env로 주입 |

## 4. ROS-MQTT 연결 구조

현재 perception 파이프라인은 다음 흐름을 가진다.

```text
realsense_3d_publisher
  -> /detected_objects

detection_transformer
  -> /detected_objects_map

trash_aggregator
  -> /confirmed_trash

trash_mqtt_bridge
  -> eco-turtle/robots/{robot_id}/events
```

MQTT bridge는 YOLO의 단일 프레임 결과가 아니라 `/confirmed_trash`를 구독한다. 이렇게 하면 N프레임 누적과 중복 제거가 끝난 쓰레기만 서버에 보고할 수 있다.

## 5. 9클래스 매핑

현재 YOLO 모델은 `ai/configs/dataset/unified_9cls.yaml` 기준 9개 클래스를 사용한다.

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

`SUCTION`은 `cigarette`, `bottle_cap`에만 사용한다. 그 외 클래스는 모두 `PUSH`로 보고한다.

## 6. 개발 우선순위

| 우선순위 | 작업 | 목표 |
|---:|---|---|
| 1 | MQTT 공통 클라이언트 골격 | dev/prod broker 연결, TLS, QoS=1, reconnect |
| 2 | 공통 envelope/topic builder | 모든 메시지의 공통 JSON 구조를 일관되게 생성 |
| 3 | `/confirmed_trash` -> `trash_detected` bridge | 탐지 확정 결과를 서버 이벤트로 publish |
| 4 | dev mosquitto 검증 | Docker broker에서 payload와 topic 확인 |
| 5 | heartbeat 발행 | 서버가 로봇 생존 여부를 확인 가능하게 함 |
| 6 | robot_status 발행 | 로봇 상태, 위치, 방향, 배터리 보고 |
| 7 | command subscribe | 서버의 `START_PATROL`, `STOP`, `CLEAN_TRASH`, `END_PLOGGING` 수신 |
| 8 | command_result 발행 | 명령 수락/거절 결과 보고 |
| 9 | trash_status_update 상태 전이 | 실제 청소 진행 상태를 서버에 보고 |
| 10 | person_detected, manual_control, bin_event 확장 | 전체 플로깅 시나리오 구현 |

## 7. Phase별 구현 계획

### Phase 1. MQTT 전송 기반

목표는 MQTT 연결과 공통 메시지 생성을 재사용 가능한 모듈로 분리하는 것이다.

구현 항목:

| 항목 | 내용 |
|---|---|
| MQTT client | `paho-mqtt` 기반 연결, TLS 옵션, reconnect 설정 |
| topic builder | `status`, `events`, `errors`, `commands`, `manual-control` 토픽 생성 |
| envelope builder | `message_id`, `type`, `robot_id`, `robot_name`, `timestamp`, `data` 생성 |
| JSON 직렬화 | `ensure_ascii=False`, QoS=1 |
| dev test | Docker mosquitto subscribe 창에서 메시지 확인 |

예상 파일:

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/mqtt_client.py
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/mqtt_messages.py
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/mqtt_topics.py
```

### Phase 2. 쓰레기 감지 이벤트 송신

목표는 `/confirmed_trash`를 구독해서 `trash_detected` 이벤트를 publish하는 것이다.

입력:

```text
/confirmed_trash
```

출력:

```text
eco-turtle/robots/{robot_id}/events
```

payload type:

```text
trash_detected
```

필수 data:

| 필드 | 설명 |
|---|---|
| `trash_id` | aggregator가 발급한 쓰레기 id |
| `plogging_id` | 현재 플로깅 id |
| `trash_type` | 9클래스 API 타입 |
| `cleaning_method` | `SUCTION` 또는 `PUSH` |
| `confidence` | YOLO confidence |
| `position` | map 좌표계 기준 `{x, y, z}` |

현재 `trash_aggregator`는 `/confirmed_trash`의 `hypothesis.class_id`에 `TRASH_TYPE:trash_id` 형식으로 값을 넣는다. 1차 구현은 이 포맷을 bridge에서 파싱한다.

### Phase 3. 로봇 생존/상태 보고

목표는 서버가 로봇의 접속 상태와 대표 상태를 볼 수 있게 하는 것이다.

구현 항목:

| 메시지 | 토픽 | 설명 |
|---|---|---|
| `heartbeat` | `eco-turtle/robots/{robot_id}/status` | 주기적 생존 보고 |
| `robot_status` | `eco-turtle/robots/{robot_id}/status` | 상태, 위치, yaw, 배터리 보고 |
| `error_report` | `eco-turtle/robots/{robot_id}/errors` | 카메라/네트워크/로컬라이제이션 오류 보고 |

초기 상태 흐름:

```text
INITIALIZING -> IDLE -> PATROLLING
```

위치와 자세는 map 좌표계 기준을 우선 사용한다. 완전한 localization 연동 전에는 사용 가능한 ROS topic을 기준으로 최소 필드부터 채운다.

### Phase 4. 서버 명령 수신

목표는 백엔드가 보낸 명령을 Jetson이 받고 결과를 응답하는 것이다.

구독 토픽:

```text
eco-turtle/robots/{robot_id}/commands
eco-turtle/robots/{robot_id}/manual-control
```

우선 처리할 command action:

| action | 1차 동작 |
|---|---|
| `START_PATROL` | `PATROLLING` 상태 전환, `command_result` publish |
| `STOP` | `IDLE` 상태 전환, `command_result` publish |
| `CLEAN_TRASH` | 목표 쓰레기 정보 저장, 접근 상태로 전환 |
| `END_PLOGGING` | 현재 작업 중단, `RETURNING_TO_START` 또는 `ENDED` 보고 |
| `EMERGENCY_STOP` | `EMERGENCY_STOPPED` 보고 |

실제 Nav2/모터 동작 연결 전에는 명령 수신과 응답, 상태 전이 publish까지 먼저 검증한다.

### Phase 5. 쓰레기 처리 상태 전이

목표는 `CLEAN_TRASH` 명령 이후 로봇의 실제 처리 단계를 `trash_status_update`로 보고하는 것이다.

흡입 흐름:

```text
SUCTION_APPROACHING
-> SUCTION_EXECUTING
-> SUCTION_VERIFYING
-> RETURNING_TO_POINT
```

밀기 흐름:

```text
PUSH_APPROACHING
-> PUSH_EXECUTING
-> PUSH_VERIFYING
-> RETURNING_TO_POINT
```

서버로 보내는 쓰레기 상태:

```text
APPROACHING
-> CLEANING
-> VERIFYING
-> COMPLETED_SUCCESS 또는 COMPLETED_FAILED
```

### Phase 6. 시나리오 확장

목표는 플로깅 데모 전체 흐름을 구현하는 것이다.

추가 구현 후보:

| 항목 | 설명 |
|---|---|
| `person_detected` | 사람 탐지 또는 별도 센서 연동 후 서버 보고 |
| `manual_control` | 서버 수동조종 입력을 로봇 제어로 연결 |
| `SPEAK`, `EXPRESS` | 스피커/표현 장치와 연결 |
| `bin_event` | 스마트 쓰레기통 담당 모듈에서 버튼/수거 이벤트 보고 |

## 8. 1차 구현 범위

1차 구현은 백엔드와 가장 먼저 붙어야 하는 경로에 집중한다.

포함:

```text
- MQTT client 공통 모듈
- topic/envelope builder
- /confirmed_trash 구독
- trash_detected publish
- heartbeat publish
- dev mosquitto 테스트
```

제외:

```text
- prod TLS 실제 연결
- command subscribe
- manual_control
- person_detected
- bin_event
- 실제 Nav2/청소 동작 연동
```

## 9. 테스트 절차

### 9.1 dev broker 실행

```bash
docker run -d --name dev-mqtt -p 1883:1883 eclipse-mosquitto:2.0 \
  sh -c 'printf "listener 1883\nallow_anonymous true\n" > /mosquitto/config/mosquitto.conf && mosquitto -c /mosquitto/config/mosquitto.conf'
```

subscribe 창:

```bash
docker exec -it dev-mqtt mosquitto_sub -t 'eco-turtle/#' -v
```

환경변수:

```bash
export MQTT_HOST=localhost
export MQTT_PORT=1883
export MQTT_USE_TLS=false
export ROBOT_ID=turtle_small_001
export ROBOT_NAME="작은 거북이"
export PLOGGING_ID=plogging_20260515_001
unset IOT_MQTT_PASSWORD
```

### 9.2 기대 결과

`/confirmed_trash`가 발행되면 subscribe 창에 다음 토픽과 payload가 보여야 한다.

```text
eco-turtle/robots/turtle_small_001/events {... "type": "trash_detected", ...}
```

heartbeat가 켜져 있으면 다음 토픽에 주기적으로 메시지가 보여야 한다.

```text
eco-turtle/robots/turtle_small_001/status {... "type": "heartbeat", ...}
```

## 10. BE 회의 확인사항

| 항목 | 확인 필요 |
|---|---|
| 9클래스 `trash_type` | `BOTTLE_CAP`, `PLASTIC_CONTAINER`, `STYROFOAM`, `GLASS_BOTTLE`를 백엔드 enum에 반영했는지 |
| `cleaning_method` | `SUCTION`은 `CIGARETTE_BUTT`, `BOTTLE_CAP`만 사용해도 되는지 |
| `plogging_id` 전달 방식 | 1차 env 고정 이후 서버 명령 또는 설정 API로 받을지 |
| `trash_id` 소유권 | Jetson aggregator 발급 id를 서버가 그대로 사용할지 |
| 좌표계 | `position`이 ROS `map` frame 기준이면 되는지 |
| 중복 처리 | Jetson은 aggregator로 1차 dedup, 서버는 QoS=1 중복 메시지 idempotent 처리 |
| prod 테스트 | `message_id` 전달 후 백엔드 Mongo 적재 확인 방식 |

## 11. 구현 원칙

- MQTT payload는 `api/messages/message_schema.md`의 envelope를 따른다.
- MQTT 토픽은 `api/transport/mqtt_topics.md`를 따른다.
- dev/prod 전환은 환경변수로만 처리한다.
- 운영 비밀번호는 코드와 Git에 저장하지 않는다.
- QoS는 1을 기본으로 사용한다.
- retained message는 사용하지 않는다.
- 이미지와 depth 원본은 MQTT JSON에 직접 넣지 않는다.
- 1차 구현은 기존 ROS 메시지 구조를 유지하고, 필요한 변환은 bridge에서 수행한다.
