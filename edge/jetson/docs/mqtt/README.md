# Jetson MQTT 문서

이 디렉터리는 Jetson ROS2 노드와 백엔드 MQTT API 계약을 연결하는 작업 기록과 절차를 둔다.

## MQTT를 쓰는 이유

로봇은 주행 중 네트워크가 끊기거나 지연될 수 있다. 이때 로봇이 백엔드 HTTP API를 직접 호출하는 방식만 쓰면, 서버 응답 지연이나 일시적인 연결 문제에 로봇 로직이 쉽게 묶일 수 있다.

MQTT는 중간에 broker를 두고 메시지를 주고받는 publish/subscribe 방식이다.

```text
Jetson robot
  publish
    |
    v
MQTT broker
    |
    v
Backend server
  subscribe
```

Jetson은 "쓰레기를 발견했다"는 이벤트를 정해진 topic에 publish한다. 백엔드는 그 topic을 subscribe하고 있다가 메시지를 받아 DB 저장, 상태 전이, 카운트 갱신 등을 수행한다.

예:

```text
Jetson publish:
eco-turtle/robots/turtle_small_001/events

Backend subscribe:
eco-turtle/robots/+/events
```

이 구조의 장점은 다음과 같다.

- 로봇과 백엔드가 직접 강하게 묶이지 않는다.
- 여러 로봇과 장치가 같은 규칙의 topic으로 확장될 수 있다.
- QoS=1을 사용하면 일시적인 재전송을 broker/client 레벨에서 다룰 수 있다.
- 개발 단계에서는 로컬 broker로 백엔드 없이 payload를 검증할 수 있다.

## Docker mosquitto의 역할

`mosquitto`는 MQTT broker 역할을 하는 서버 프로그램 이름이다. MQTT에서는 Jetson과 백엔드가 직접 붙는 대신, 중간에서 메시지를 받아주고 전달해주는 서버가 필요하다. 이 중간 서버를 MQTT broker라고 부른다.

```text
Jetson
  -> MQTT broker
  -> Backend
```

개발 단계에서는 실제 운영 broker에 바로 붙지 않는다. 대신 Jetson 안에서 Docker로 `mosquitto`라는 테스트용 MQTT broker를 띄워서 로컬 테스트를 한다.

```text
dev:
Jetson ROS2 node
  -> localhost:1883
  -> Docker mosquitto
```

여기서 `Docker mosquitto`는 "Docker 컨테이너 안에서 실행 중인 mosquitto MQTT 서버"라는 뜻이다. 백엔드 서버와 연결된 것이 아니라, Jetson 코드가 MQTT 메시지를 제대로 보내는지 확인하기 위한 로컬 테스트용 broker다.

```text
Jetson 코드
  -> localhost:1883
  -> Docker 안의 mosquitto
```

이 dev broker는 백엔드와 무관하다. 인터넷, TLS, 운영 비밀번호 없이도 Jetson 코드가 올바른 topic과 JSON payload를 publish하는지 확인할 수 있다.

운영 단계에서는 같은 코드를 환경변수만 바꿔 `echoturtle.kr:8883` TLS broker에 연결한다.

```text
prod:
Jetson ROS2 node
  -> echoturtle.kr:8883 TLS
  -> Backend subscriber
```

`echoturtle.kr`은 운영 환경에서 사용하는 실제 MQTT broker 서버 주소다. 웹사이트 주소처럼 보이지만, 여기서는 Jetson이 MQTT로 접속할 서버 주소로 사용한다.

정리하면 다음과 같다.

| 구분 | 접속 대상 | 의미 |
|---|---|---|
| dev | `localhost:1883` | Jetson 내부 Docker mosquitto 테스트 broker |
| prod | `echoturtle.kr:8883` | 백엔드/인프라팀이 준비한 실제 운영 MQTT broker |

포트 의미:

| 포트 | 용도 |
|---|---|
| `1883` | 암호화 없는 일반 MQTT. 로컬 dev 테스트용 |
| `8883` | TLS 암호화가 적용된 MQTT. 운영 broker용 |

### 참고: TLS란?

TLS는 네트워크 통신을 암호화하고 상대 서버를 확인하기 위한 보안 방식이다. 웹에서 `https://`가 HTTP에 TLS를 얹은 보안 연결인 것처럼, MQTT도 TLS를 얹어 운영 broker와 안전하게 통신할 수 있다.

```text
평문 MQTT:
Jetson -> 메시지 내용이 그대로 보일 수 있음 -> broker

MQTT over TLS:
Jetson -> 암호화된 메시지 -> broker
```

운영에서 TLS를 쓰는 이유는 다음과 같다.

- MQTT 비밀번호가 네트워크 중간에서 노출되지 않게 한다.
- 쓰레기 탐지, 로봇 상태 같은 payload가 중간에서 읽히지 않게 한다.
- Jetson이 진짜 `echoturtle.kr` 서버에 붙는지 인증서로 확인한다.

그래서 로컬 dev에서는 단순한 `1883` 평문 MQTT를 쓰고, 운영 prod에서는 `8883` TLS MQTT를 쓴다.

## ROS2와 MQTT의 관계

ROS2는 로봇 내부 프로세스끼리 데이터를 주고받는 통신이다. 예를 들어 perception 노드는 `/confirmed_trash` topic으로 확정된 쓰레기 정보를 발행한다.

MQTT는 로봇 밖의 백엔드 서버와 데이터를 주고받는 통신이다.

```text
ROS2 내부:
realsense_3d_publisher -> detection_transformer -> trash_aggregator

외부 연동:
trash_mqtt_bridge -> MQTT broker -> backend
```

따라서 MQTT bridge는 ROS2 메시지를 백엔드 JSON 계약으로 바꾸는 번역기 역할을 한다.

```text
/confirmed_trash
  -> trash_mqtt_bridge
  -> {"type": "trash_detected", ...}
  -> eco-turtle/robots/{robot_id}/events
```

## 패키지를 분리한 이유

MQTT 기능은 perception만의 책임이 아니다. 앞으로 다음 기능들이 모두 MQTT API 계약과 연결된다.

- 쓰레기 발견 보고: perception
- 로봇 위치/상태 보고: localization, navigation
- 서버 명령 수신: navigation, control
- 수동조종: control
- 오류 보고: 전체 시스템
- 쓰레기 처리 상태 보고: navigation, cleaning actuator

그래서 `trashbot_perception` 안에 MQTT 코드를 넣지 않고, 별도 패키지인 `trashbot_mqtt_bridge`로 분리한다.

```text
trashbot_perception
  - 카메라
  - YOLO
  - depth
  - 좌표 변환
  - 쓰레기 확정

trashbot_mqtt_bridge
  - MQTT 연결
  - topic 생성
  - JSON envelope 생성
  - ROS2 topic -> MQTT message 변환
  - backend command 수신
```

이렇게 나누면 perception은 계속 "탐지"에 집중하고, 백엔드 계약이 바뀌어도 MQTT bridge 쪽에서 대응할 수 있다.

## Phase 문서

| 문서 | 내용 |
|---|---|
| [Phase 1 MQTT Bridge 패키지 골격](phase1_mqtt_bridge_package_skeleton.md) | `trashbot_mqtt_bridge` 패키지 분리, MQTT 공통 모듈, 9클래스 매핑 |
| [Phase 2 Trash Event Bridge](phase2_trash_event_bridge.md) | `/confirmed_trash`를 MQTT `trash_detected` 이벤트로 변환 |
| [Phase 3 Robot Status and Heartbeat](phase3_robot_status_heartbeat.md) | 로봇 생존 신호와 상태를 MQTT `status` topic으로 주기 보고 |
| [Phase 4 Server Command Bridge](phase4_server_command_bridge.md) | 서버 MQTT `command`를 ROS2 `/commands` topic으로 전달 |
| [Phase 5 Trash Photo Upload](phase5_trash_photos_upload.md) | `/trash_snapshots`의 service crop을 S3에 업로드하고 `image_url` 포함 이벤트 송신 |
| [Real Broker Integration Test Plan](real_broker_integration_test_plan.md) | 실제 MQTT broker 기준 BE 구현 전/후 연동 테스트 절차 |
| [Jetson Python Venv and ROS2 Runtime Setup](jetson_venv_runtime_setup.md) | Jetson에서 venv 생성, requirements 설치, ROS2/venv source 순서 정리 |

## 학습 문서

| 문서 | 내용 |
|---|---|
| [Learning: Phase 1 MQTT Bridge Foundation](learning_phase1_mqtt_foundation.md) | MQTT 공통 모듈, topic/message/client 구조와 Python 문법 |
| [Learning: Phase 2 and Phase 3 ROS2 Nodes](learning_phase2_3_ros2_nodes.md) | ROS2 Python node, timer/subscription callback, launch, setup.py 구조 |
| [Learning: Phase 4 Server Command Bridge](learning_phase4_server_command_bridge.md) | MQTT subscribe callback, command JSON 검증, ROS2 `/commands` publish 흐름 |
