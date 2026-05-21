# Phase 2: Trash Event Bridge

날짜: 2026-05-16  
범위: Jetson ROS2 workspace  
패키지: `trashbot_mqtt_bridge`

## 목표

Phase 2의 목표는 ROS2의 `/confirmed_trash` topic을 백엔드 MQTT `trash_detected` 이벤트로 변환하는 실제 bridge 노드를 구현하는 것이다.

```text
/confirmed_trash
  -> trash_event_bridge
  -> eco-turtle/robots/{robot_id}/events
  -> {"type": "trash_detected", ...}
```

Phase 1에서 만든 공통 모듈을 사용한다.

- `mqtt_client.py`: MQTT broker 연결과 JSON publish
- `mqtt_topics.py`: MQTT topic 생성
- `mqtt_messages.py`: 백엔드 envelope/payload 생성

## 입력과 출력

여기서 입력과 출력은 파일 입출력이 아니다. `trash_event_bridge` 노드가 어느 통신에서 데이터를 받아서 어느 통신으로 보내는지를 뜻한다.

```text
입력: ROS2 topic
출력: MQTT topic
```

`trash_event_bridge`는 ROS2 메시지를 백엔드가 이해하는 MQTT JSON 메시지로 바꾸는 번역기다.

```text
trash_aggregator
  -> /confirmed_trash              # ROS2 topic
  -> trash_event_bridge
  -> eco-turtle/robots/{robot_id}/events   # MQTT topic
  -> Backend
```

### ROS2 입력

```text
/confirmed_trash
```

메시지 타입:

```text
vision_msgs/msg/Detection3DArray
```

이 topic은 `trash_aggregator`가 발행한다. 의미는 "여러 프레임에서 반복 확인되어 진짜 쓰레기로 확정된 객체"다.

`trash_event_bridge`는 이 ROS2 topic을 구독한다.

```text
trash_aggregator가 publish
trash_event_bridge가 subscribe
```

현재 `trash_aggregator`는 확정된 쓰레기를 `/confirmed_trash`로 1회 발행한다. 이때 ROS2 메시지 안에는 다음 정보가 들어 있다.

| 정보 | ROS2 메시지 위치 | 예시 |
|---|---|---|
| 쓰레기 타입 + id | `det.results[0].hypothesis.class_id` | `BOTTLE_CAP:trash_20260516_duri_000001` |
| confidence | `det.results[0].hypothesis.score` | `0.91` |
| 위치 | `det.bbox.center.position` | `x=1.2, y=3.4, z=0.0` |

`class_id`는 다음 형식으로 저장한다.

```text
TRASH_TYPE:trash_id
```

예:

```text
BOTTLE_CAP:trash_20260516_duri_000001
CIGARETTE_BUTT:trash_20260516_duri_000002
PLASTIC_BOTTLE:trash_20260516_duri_000003
```

즉 ROS2 입력 메시지를 사람이 읽기 쉽게 풀면 다음과 같다.

```text
trash_type: BOTTLE_CAP
trash_id: trash_20260516_duri_000001
confidence: 0.91
position: x=1.2, y=3.4, z=0.0
```

### MQTT 출력

topic:

```text
eco-turtle/robots/{robot_id}/events
```

이 topic은 `trash_event_bridge`가 publish한다. 백엔드는 이 topic을 subscribe해서 메시지를 받는다.

```text
trash_event_bridge가 publish
backend가 subscribe
```

payload type:

```text
trash_detected
```

`trash_event_bridge`는 ROS2 입력에서 읽은 쓰레기 정보를 백엔드 message schema에 맞는 JSON으로 변환한다.

payload 예:

```json
{
  "message_id": "msg_20260516_ab12cd",
  "type": "trash_detected",
  "robot_id": "turtle_small_001",
  "robot_name": "작은 거북이",
  "timestamp": "2026-05-16T10:00:00+09:00",
  "data": {
    "trash_id": "trash_20260516_duri_000001",
    "plogging_id": "plogging_20260516_001",
    "trash_type": "BOTTLE_CAP",
    "cleaning_method": "SUCTION",
    "confidence": 0.91,
    "position": {
      "x": 1.2,
      "y": 3.4,
      "z": 0.0
    }
  }
}
```

## 구현 파일

```text
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/trashbot_mqtt_bridge/trash_event_bridge.py
edge/jetson/ros2_ws/src/trashbot_mqtt_bridge/launch/trash_event_bridge.launch.py
```

Phase 2에서는 Phase 1에서 만든 공통 MQTT 모듈을 사용해서 실제 ROS2 -> MQTT 변환 노드를 붙인다.

| 파일 | 역할 |
|---|---|
| `trash_event_bridge.py` | `/confirmed_trash`를 구독하고 MQTT `trash_detected` 이벤트를 publish하는 메인 노드 |
| `launch/trash_event_bridge.launch.py` | `ros2 launch`로 bridge를 실행하기 위한 launch 파일 |
| `setup.py` | `ros2 run trashbot_mqtt_bridge trash_event_bridge` 명령이 가능하도록 console script 등록 |
| `package.xml` | ROS2 실행/launch에 필요한 의존성 선언 |
| `mqtt_client.py` | Phase 1 공통 모듈. MQTT broker 연결과 JSON publish 담당 |
| `mqtt_topics.py` | Phase 1 공통 모듈. `eco-turtle/robots/{robot_id}/events` topic 생성 담당 |
| `mqtt_messages.py` | Phase 1 공통 모듈. `trash_detected` payload 생성 담당 |

### `trash_event_bridge.py`

이 파일이 Phase 2의 핵심 구현이다.

입력:

```text
/confirmed_trash
```

출력:

```text
eco-turtle/robots/{robot_id}/events
```

처리 흐름:

```text
Detection3DArray
  -> Detection3D 하나씩 순회
  -> det.results[0].hypothesis.class_id 파싱
  -> det.bbox.center.position 추출
  -> trash_detected payload 생성
  -> MQTT publish
```

`trash_aggregator`는 확정된 쓰레기 정보를 `Detection3D`의 첫 번째 hypothesis에 아래 형식으로 넣는다.

```text
TRASH_TYPE:trash_id
```

예:

```text
BOTTLE_CAP:trash_20260516_duri_000001
```

`trash_event_bridge.py`는 이 값을 파싱해서 아래 두 값으로 나눈다.

```text
trash_type = BOTTLE_CAP
trash_id = trash_20260516_duri_000001
```

그리고 같은 `trash_id`는 중복 publish하지 않도록 메모리에 기록한다.

```text
published_trash_ids
```

이 중복 방지는 `trash_aggregator`가 같은 쓰레기를 여러 번 확정하거나, mock 테스트 중 같은 id를 다시 보낼 때 백엔드에 같은 쓰레기 이벤트가 반복 저장되는 것을 막기 위한 최소 보호 장치다.

### `trash_event_bridge.launch.py`

이 파일은 launch 방식으로 bridge를 실행하기 위한 진입점이다.

```bash
ros2 launch trashbot_mqtt_bridge trash_event_bridge.launch.py
```

launch 파일은 아래 값을 launch argument로 받는다.

| launch argument | 기본값 |
|---|---|
| `robot_id` | `ROBOT_ID` 환경변수 또는 `turtle_small_001` |
| `robot_name` | `ROBOT_NAME` 환경변수 또는 `작은 거북이` |
| `plogging_id` | `PLOGGING_ID` 환경변수 또는 `plogging_dev_001` |

즉 단순 실행은 `ros2 run`으로 하고, 나중에 여러 노드를 한 번에 띄우거나 launch argument를 명시하고 싶을 때는 `ros2 launch`를 사용한다.

### `setup.py`

`setup.py`에는 console script를 등록한다.

```python
'trash_event_bridge = trashbot_mqtt_bridge.trash_event_bridge:main'
```

이 등록이 있어야 아래 명령으로 노드를 실행할 수 있다.

```bash
ros2 run trashbot_mqtt_bridge trash_event_bridge
```

### `package.xml`

`package.xml`에는 launch 실행을 위해 다음 의존성을 추가한다.

```xml
<exec_depend>launch</exec_depend>
<exec_depend>launch_ros</exec_depend>
```

또한 MQTT publish와 ROS2 메시지 처리를 위해 다음 의존성이 필요하다.

```xml
<exec_depend>rclpy</exec_depend>
<exec_depend>vision_msgs</exec_depend>
<exec_depend>python3-paho-mqtt</exec_depend>
```

`vision_msgs`는 `/confirmed_trash`의 `Detection3DArray` 메시지를 읽기 위해 필요하고, `python3-paho-mqtt`는 시스템 Python으로 실행되는 ROS2 console script에서 MQTT client를 import하기 위해 필요하다.

## 노드 역할

`trash_event_bridge` 노드는 다음 일을 한다.

1. `/confirmed_trash`를 구독한다.
2. 각 `Detection3D`의 첫 번째 hypothesis를 읽는다.
3. `class_id`를 `TRASH_TYPE:trash_id` 형식으로 파싱한다.
4. bbox center position을 map 좌표로 사용한다.
5. `trash_detected` payload를 만든다.
6. `eco-turtle/robots/{robot_id}/events` topic으로 MQTT publish한다.
7. 같은 `trash_id`는 중복 publish하지 않는다.

## 환경변수와 ROS 파라미터

노드는 `robot_id`, `robot_name`, `plogging_id`를 ROS 파라미터로 받는다. 기본값은 환경변수에서 읽는다.

| 값 | ROS parameter | 환경변수 | 기본값 |
|---|---|---|---|
| 로봇 id | `robot_id` | `ROBOT_ID` | `turtle_small_001` |
| 로봇 이름 | `robot_name` | `ROBOT_NAME` | `작은 거북이` |
| 플로깅 id | `plogging_id` | `PLOGGING_ID` | `plogging_dev_001` |

MQTT 연결 설정은 Phase 1의 `MqttSettings.from_env()`를 사용한다.

| 환경변수 | dev 예시 | prod 기본값 |
|---|---|---|
| `MQTT_HOST` | `localhost` | `echoturtle.kr` |
| `MQTT_PORT` | `1883` | `8883` |
| `MQTT_USE_TLS` | `false` | `true` |
| `MQTT_USERNAME` | 비워도 됨 | `iot-server` |
| `IOT_MQTT_PASSWORD` | 없음 | 운영 비밀번호 |

`MQTT_USE_TLS=false`는 MQTT 연결을 암호화하지 않는다는 뜻이다. 로컬 Docker mosquitto dev broker는 평문 MQTT 포트인 `1883`으로 띄우기 때문에 TLS를 끈다.

```text
dev:
  MQTT_HOST=localhost 또는 노트북 IP
  MQTT_PORT=1883
  MQTT_USE_TLS=false

prod:
  MQTT_HOST=echoturtle.kr
  MQTT_PORT=8883
  MQTT_USE_TLS=true
```

TLS는 운영 서버와 통신할 때 비밀번호와 payload가 네트워크 중간에서 그대로 보이지 않도록 암호화하는 설정이다. 개발 중 로컬 broker는 테스트 편의성을 위해 TLS 없이 사용한다.

로컬 dev broker는 아래 설정으로 실행한다.

```text
allow_anonymous true
```

즉 개발용 Docker mosquitto는 username/password 인증을 요구하지 않는다. 그래서 dev 테스트에서는 `MQTT_USERNAME`을 빈 값으로 두고, 운영 비밀번호 환경변수인 `IOT_MQTT_PASSWORD`도 제거한다.

```bash
export MQTT_USERNAME=
unset IOT_MQTT_PASSWORD
```

`export MQTT_USERNAME=`은 "변수는 있지만 값은 비어 있음"이라는 뜻이다. 현재 bridge 코드에서는 username이 빈 값이면 MQTT client에 username/password를 설정하지 않는다.

`unset IOT_MQTT_PASSWORD`는 환경변수 자체를 지운다는 뜻이다. 이전 터미널에서 운영 비밀번호를 넣어둔 적이 있어도 dev 테스트에 섞이지 않게 하기 위한 정리 단계다.

## 빌드 확인

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws

colcon build --symlink-install --packages-select trashbot_mqtt_bridge
```

성공 기준:

```text
Finished <<< trashbot_mqtt_bridge
Summary: 1 package finished
```

## 파싱 로직 단독 확인

MQTT broker 없이도 `/confirmed_trash` 파싱 함수는 확인할 수 있다.

```bash
cd /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/src/trashbot_mqtt_bridge

python3 - <<'PY'
from vision_msgs.msg import Detection3D, ObjectHypothesisWithPose
from trashbot_mqtt_bridge.trash_event_bridge import parse_confirmed_detection

det = Detection3D()
hyp = ObjectHypothesisWithPose()
hyp.hypothesis.class_id = "BOTTLE_CAP:trash_20260516_duri_000001"
hyp.hypothesis.score = 0.91
det.results.append(hyp)
det.bbox.center.position.x = 1.2
det.bbox.center.position.y = 3.4
det.bbox.center.position.z = 0.0

parsed = parse_confirmed_detection(det)
print(parsed)
print(parsed.position)
PY
```

기대 출력:

```text
ConfirmedTrash(trash_type='BOTTLE_CAP', trash_id='trash_20260516_duri_000001', confidence=0.91, x=1.2, y=3.4, z=0.0)
{'x': 1.2, 'y': 3.4, 'z': 0.0}
```

## dev MQTT 테스트 절차

Phase 2부터는 실제 MQTT publish를 확인하므로 dev broker가 필요하다.

Docker는 Python 가상환경에 설치하는 라이브러리가 아니다. OS에 설치하는 시스템 도구이므로 `.venv`를 활성화할 필요가 없다.

```text
Python venv:
  paho-mqtt, rclpy 실행 환경

Docker:
  mosquitto broker 컨테이너 실행 도구
```

Jetson에서 `paho-mqtt` 같은 Python 패키지가 없어서 노드가 실행되지 않으면 먼저 venv 또는 시스템 Python 의존성을 확인한다.

```text
참고 문서:
edge/jetson/docs/mqtt/jetson_venv_runtime_setup.md
```

ROS2 Python 노드는 venv를 활성화해도 항상 venv Python으로 실행된다고 단정하면 안 된다. `ros2 run`으로 실행되는 console script의 첫 줄이 어떤 Python을 가리키는지 확인해야 한다.

확인:

```bash
which python
head -1 /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/trashbot_mqtt_bridge/lib/trashbot_mqtt_bridge/trash_event_bridge
```

예를 들어 다음처럼 나오면 현재 터미널의 `python`은 venv를 보고 있다.

```text
/home/jetson/S14P31C205/edge/jetson/.venv/bin/python
```

하지만 console script 첫 줄이 아래처럼 되어 있으면 `ros2 run`은 시스템 Python으로 노드를 실행한다.

```text
#!/usr/bin/python3
```

이 경우 venv에 `paho-mqtt`가 설치되어 있어도 `ros2 run` 안에서는 못 찾을 수 있다. 해결은 둘 중 하나다.

| 방법 | 언제 사용 | 명령 |
|---|---|---|
| 시스템 Python에 설치 | Jetson ROS2 실행 스크립트가 `#!/usr/bin/python3`일 때 가장 단순함 | `sudo apt install -y python3-paho-mqtt` |
| venv Python으로 빌드 | venv 기반 실행으로 통일하고 싶을 때 | venv 활성화 후 `python -m colcon build ...` |

현재 Jetson에서는 `package.xml`에도 `python3-paho-mqtt` 의존성을 둔다. 따라서 ROS2 console script가 시스템 Python을 사용한다면 `sudo apt install -y python3-paho-mqtt` 방식이 가장 덜 꼬인다.

먼저 테스트 방식을 하나 고른다.

| 방식 | broker 실행 위치 | bridge 실행 위치 | MQTT_HOST | 언제 쓰나 |
|---|---|---|---|---|
| A. Jetson 단독 테스트 | Jetson | Jetson | `localhost` | 실제 로봇 환경에서 가장 단순하게 확인 |
| B. Jetson -> 노트북 broker | 노트북 | Jetson | 노트북 IP | 노트북에서 메시지를 편하게 보고 싶을 때 |
| C. 노트북 단독 테스트 | 노트북 | 노트북 | `localhost` | Jetson 없이 mock 메시지로 개발 검증 |

### 공통: Docker 설치 여부 확인

Docker broker를 띄울 장비에서 확인한다. A는 Jetson, B와 C는 노트북에서 실행한다.

```bash
docker --version
docker ps
```

`Docker version ...`이 나오면 설치된 상태다. `docker ps`에서 아래처럼 헤더만 보이면 실행 중인 컨테이너가 없다는 뜻이고 정상이다.

```text
CONTAINER ID   IMAGE     COMMAND   CREATED   STATUS    PORTS     NAMES
```

Docker가 없으면 broker를 띄울 장비에 설치한다.

```bash
sudo apt update
sudo apt install -y docker.io
sudo usermod -aG docker $USER
newgrp docker
```

권한 문제가 나면 로그아웃 후 다시 로그인하거나 `newgrp docker`를 다시 실행한다.

### 공통: dev-mqtt broker 실행/확인

Docker broker를 띄울 장비에서 실행한다.

```bash
docker run -d --name dev-mqtt -p 1883:1883 eclipse-mosquitto:2.0 \
  sh -c 'printf "listener 1883\nallow_anonymous true\n" > /mosquitto/config/mosquitto.conf && mosquitto -c /mosquitto/config/mosquitto.conf'
```

이미 `dev-mqtt` 컨테이너가 있으면:

```bash
docker start dev-mqtt
```

broker 실행 확인:

```bash
docker ps
```

`docker ps`는 현재 실행 중인 컨테이너만 보여준다. `dev-mqtt`가 안 보인다고 해서 Docker나 컨테이너가 없는 것은 아닐 수 있다. 꺼진 컨테이너까지 보려면 `docker ps -a`를 사용한다.

상태별 의미:

| 명령 결과 | 의미 | 다음 행동 |
|---|---|---|
| `docker ps`에 `dev-mqtt`가 `Up ...`으로 보임 | broker 실행 중 | 바로 bridge 테스트 가능 |
| `docker ps`에는 없고 `docker ps -a`에 `Exited ... dev-mqtt`가 보임 | 컨테이너는 있지만 꺼져 있음 | `docker start dev-mqtt` |
| `docker ps`에는 없고 `docker ps -a`에 `Created ... dev-mqtt`가 보임 | 생성은 됐지만 실행 실패 | `docker logs dev-mqtt` 확인 후 필요하면 `docker rm dev-mqtt` |
| `docker ps -a`에도 `dev-mqtt`가 없음 | 컨테이너가 아직 없음 | `docker run ...`으로 새로 생성 |

정상 실행 예:

```text
CONTAINER ID   IMAGE                   STATUS              PORTS                                         NAMES
c41e4b94a8dc   eclipse-mosquitto:2.0   Up About a minute   0.0.0.0:1883->1883/tcp, [::]:1883->1883/tcp   dev-mqtt
```

메시지 확인용 subscribe 창을 별도 터미널에 열어둔다.

```bash
docker exec -it dev-mqtt mosquitto_sub -t 'eco-turtle/#' -v
```

다른 터미널에서 테스트 메시지를 publish한다.

```bash
docker exec dev-mqtt mosquitto_pub -t 'eco-turtle/test' -m 'hello'
```

subscribe 창에 다음이 보이면 dev broker가 정상 동작하는 것이다.

```text
eco-turtle/test hello
```

### A. Jetson 단독 테스트

구조:

```text
Jetson
  ROS2 /confirmed_trash
  trash_event_bridge
  Docker mosquitto localhost:1883
```

Jetson에서 Docker 설치 확인과 `dev-mqtt` broker 실행을 모두 진행한다.

Jetson에서 bridge 환경변수 설정:

```bash
export MQTT_HOST=localhost
export MQTT_PORT=1883
export MQTT_USE_TLS=false
export MQTT_USERNAME=
unset IOT_MQTT_PASSWORD

export ROBOT_ID=turtle_small_001
export ROBOT_NAME="작은 거북이"
export PLOGGING_ID=plogging_20260516_001
```

Jetson에서 bridge 실행:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge trash_event_bridge
```

launch로 실행:

```bash
ros2 launch trashbot_mqtt_bridge trash_event_bridge.launch.py
```

### B. Jetson에서 실행하고 노트북 broker로 publish

구조:

```text
Jetson
  ROS2 /confirmed_trash
  trash_event_bridge
    |
    v
Laptop
  Docker mosquitto <노트북_IP>:1883
```

노트북에서 Docker 설치 확인과 `dev-mqtt` broker 실행을 진행한다. subscribe 창도 노트북에서 열어둔다.

노트북 IP 확인:

```bash
hostname -I
```

Jetson에서 노트북 broker 접근 확인:

```bash
nc -vz <노트북_IP> 1883
```

`succeeded` 또는 `open`이 보이면 Jetson에서 노트북 broker에 접근 가능하다. Jetson과 노트북은 같은 Wi-Fi나 같은 핫스팟에 있어야 한다.

Jetson에서 bridge 환경변수 설정:

```bash
export MQTT_HOST=<노트북_IP>
export MQTT_PORT=1883
export MQTT_USE_TLS=false
export MQTT_USERNAME=
unset IOT_MQTT_PASSWORD

export ROBOT_ID=turtle_small_001
export ROBOT_NAME="작은 거북이"
export PLOGGING_ID=plogging_20260516_001
```

예:

```bash
export MQTT_HOST=192.168.0.23
```

Jetson에서 bridge 실행:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge trash_event_bridge
```

정상 실행 로그 예:

```text
[INFO] [trash_event_bridge]: trash_event_bridge 시작: /confirmed_trash -> eco-turtle/robots/turtle_small_001/events (robot_id=turtle_small_001, plogging_id=plogging_20260516_001, mqtt=<노트북_IP>:1883, tls=False)
```

#### Jetson -> 노트북 broker 통신 검증

이 bridge의 방향은 다음과 같다.

```text
Jetson ROS2 /confirmed_trash
  -> trash_event_bridge
  -> Laptop MQTT broker
  -> Laptop mosquitto_sub
```

따라서 노트북에서 MQTT 메시지를 publish해서 테스트하는 것이 아니라, Jetson에서 ROS2 mock `/confirmed_trash`를 발행하고 노트북에서 MQTT publish 결과를 확인한다.

노트북 터미널 1에서 broker가 켜져 있는지 확인한다.

```bash
docker ps
```

노트북 터미널 2에서 MQTT subscribe 창을 열어둔다.

```bash
docker exec -it dev-mqtt mosquitto_sub -t 'eco-turtle/#' -v
```

Jetson 터미널 1에서는 `trash_event_bridge`를 실행해둔다.

```bash
ros2 run trashbot_mqtt_bridge trash_event_bridge
```

Jetson 터미널 2에서 mock `/confirmed_trash`를 한 번 발행한다.

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 topic pub --once /confirmed_trash vision_msgs/msg/Detection3DArray "
detections:
- results:
  - hypothesis:
      class_id: 'BOTTLE_CAP:trash_test_001'
      score: 0.91
    pose:
      pose:
        position:
          x: 0.0
          y: 0.0
          z: 0.0
  bbox:
    center:
      position:
        x: 1.2
        y: 3.4
        z: 0.0
"
```

노트북 subscribe 창에서 다음 topic과 payload가 보이면 성공이다.

```text
eco-turtle/robots/turtle_small_001/events {"message_id":...,"type":"trash_detected",...}
```

검증된 흐름:

```text
Jetson mock /confirmed_trash
  -> trash_event_bridge
  -> Laptop MQTT broker <노트북_IP>:1883
  -> Laptop mosquitto_sub 수신
```

#### Jetson -> 노트북 broker 문제 해결

실제 검증 중 확인한 문제와 해결 방법이다.

##### 운영 broker로 붙는 경우

증상:

```text
mqtt=echoturtle.kr:8883, tls=True
```

의미:

```text
MQTT dev 환경변수가 설정되지 않아 기본 prod 설정으로 실행됨
```

해결:

```bash
export MQTT_HOST=<노트북_IP>
export MQTT_PORT=1883
export MQTT_USE_TLS=false
export MQTT_USERNAME=
unset IOT_MQTT_PASSWORD
```

dev 모드 정상 로그:

```text
mqtt=<노트북_IP>:1883, tls=False
```

##### `Connection refused`

증상:

```text
[trash_event_bridge] 시작 실패: [Errno 111] Connection refused
```

의미:

```text
bridge가 지정한 컴퓨터까지는 찾아갔지만, 그 컴퓨터의 1883 포트에서 MQTT broker가 연결을 받아주고 있지 않음
```

조금 풀어서 쓰면 다음과 같다.

```text
MQTT_HOST=localhost
  -> Jetson 자기 자신에게 접속
  -> Jetson의 1883 포트에 broker가 없으면 Connection refused

MQTT_HOST=<노트북_IP>
  -> Jetson에서 노트북으로 접속
  -> 노트북의 1883 포트에 broker가 없으면 Connection refused
```

즉 주소가 틀린 문제라기보다는, 해당 주소의 `1883` 포트에서 기다리는 MQTT broker가 없거나 꺼져 있는 상태다.

Jetson 단독 테스트에서 `MQTT_HOST=localhost`라면 Jetson의 `1883` 포트에 broker가 떠 있어야 한다.

노트북 broker 테스트라면 노트북의 `1883` 포트에 broker가 떠 있어야 하고, Jetson의 `MQTT_HOST`는 노트북 IP여야 한다.

broker를 띄운 장비에서 확인:

```bash
docker ps
docker ps -a
```

`docker ps -a`에 `dev-mqtt   Exited ...`가 보이면 컨테이너는 있지만 꺼져 있는 상태다.

```bash
docker start dev-mqtt
```

정상 상태:

```text
dev-mqtt   Up ...   0.0.0.0:1883->1883/tcp
```

##### `dev-mqtt` 컨테이너 이름 충돌

증상:

```text
Conflict. The container name "/dev-mqtt" is already in use
```

의미:

```text
dev-mqtt 컨테이너가 이미 만들어져 있음
```

확인:

```bash
docker ps -a
```

예:

```text
dev-mqtt   Exited (255)
```

꺼져 있는 컨테이너를 다시 켠다.

```bash
docker start dev-mqtt
docker ps
```

정상 상태:

```text
dev-mqtt   Up ...   0.0.0.0:1883->1883/tcp
```

### C. 노트북 단독 테스트

구조:

```text
Laptop
  mock /confirmed_trash
  trash_event_bridge
  Docker mosquitto localhost:1883
```

노트북에서 Docker 설치 확인과 `dev-mqtt` broker 실행을 진행한다. bridge도 노트북에서 실행한다.

노트북에서 bridge 환경변수 설정:

```bash
export MQTT_HOST=localhost
export MQTT_PORT=1883
export MQTT_USE_TLS=false
export MQTT_USERNAME=
unset IOT_MQTT_PASSWORD

export ROBOT_ID=turtle_small_001
export ROBOT_NAME="작은 거북이"
export PLOGGING_ID=plogging_20260516_001
```

노트북에서 bridge 실행:

```bash
source /opt/ros/humble/setup.bash
source /home/ssafy/turtle/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 run trashbot_mqtt_bridge trash_event_bridge
```

이 방식은 별도의 mock publisher로 `/confirmed_trash`를 발행해야 MQTT 메시지가 나온다.

### 기대 결과

`/confirmed_trash`가 발행되면 subscribe 창에 다음 topic이 보여야 한다.

```text
eco-turtle/robots/turtle_small_001/events
```

payload 안에는 다음 필드가 있어야 한다.

```text
"type":"trash_detected"
"robot_id":"turtle_small_001"
"data":{"trash_id":...}
"trash_type":"..."
"cleaning_method":"..."
"position":{"x":...,"y":...,"z":...}
```

## dev broker 문제 해결 노트

노트북에서 Docker mosquitto dev broker를 준비하면서 확인한 문제와 해결 방법이다.

### Docker 설치 여부

```bash
docker --version
docker ps
```

`Docker version ...`이 나오면 Docker는 설치된 상태다.

`docker ps`에서 아래처럼 헤더만 보이면 Docker는 설치되어 있지만 현재 실행 중인 컨테이너가 없다는 뜻이다.

```text
CONTAINER ID   IMAGE     COMMAND   CREATED   STATUS    PORTS     NAMES
```

### Docker 권한 문제

증상:

```text
permission denied while trying to connect to the docker API at unix:///var/run/docker.sock
```

원인:

```text
현재 사용자가 docker 그룹 권한을 아직 적용받지 못함
```

해결:

```bash
sudo usermod -aG docker $USER
newgrp docker
```

확인:

```bash
groups
docker ps
```

`groups` 출력에 `docker`가 있어야 한다. `newgrp docker` 후에도 문제가 남으면 터미널을 새로 열거나 로그아웃/로그인한다.

### 1883 포트 충돌

증상:

```text
failed to bind host port 0.0.0.0:1883/tcp: address already in use
```

의미:

```text
노트북 또는 Jetson의 1883 포트를 이미 다른 프로세스가 사용 중
```

확인:

```bash
sudo lsof -i :1883
```

예시:

```text
COMMAND      PID      USER   FD   TYPE  DEVICE SIZE/OFF NODE NAME
mosquitto 354517 mosquitto    5u  IPv4 2521055      0t0  TCP localhost:1883 (LISTEN)
```

이 경우 예전에 설치한 OS mosquitto broker가 이미 실행 중인 것이다.

정리:

| 이름 | 역할 | 권장 |
|---|---|---|
| `mosquitto` | OS에 설치된 MQTT broker 서버 | Docker 방식으로 통일하려면 삭제 또는 중지 |
| `mosquitto-clients` | `mosquitto_pub`, `mosquitto_sub` CLI 테스트 도구 | 유지 추천 |
| Docker | 컨테이너 실행 도구 | 유지 |
| `eclipse-mosquitto` | Docker로 실행하는 MQTT broker 이미지 | dev broker로 사용 |

OS mosquitto broker를 끄려면:

```bash
sudo systemctl stop mosquitto
sudo systemctl disable mosquitto
```

아예 삭제하려면:

```bash
sudo apt remove -y mosquitto
```

CLI 도구는 유지한다.

```bash
sudo apt install -y mosquitto-clients
```

### Created 상태의 실패 컨테이너 정리

포트 충돌 등으로 `docker run`이 실패하면 컨테이너가 생성만 되고 실행되지 않을 수 있다.

확인:

```bash
docker ps -a
```

예시:

```text
CONTAINER ID   IMAGE                   STATUS    NAMES
f9c92607e0c9   eclipse-mosquitto:2.0   Created   dev-mqtt
```

정리:

```bash
docker rm dev-mqtt
```

### Docker broker 상태 읽기

```bash
docker ps
docker ps -a
```

자주 보는 상태는 다음과 같다.

| 상태 | 보이는 위치 | 의미 | 처리 |
|---|---|---|---|
| `Up About a minute` | `docker ps`, `docker ps -a` | 실행 중 | 정상 |
| `Exited (255)` | `docker ps -a` | 컨테이너가 꺼짐 | `docker start dev-mqtt` |
| `Created` | `docker ps -a` | 생성만 되고 실행되지 않음 | `docker logs dev-mqtt` 확인, 필요 시 `docker rm dev-mqtt` |
| 아무것도 안 보임 | `docker ps -a` | 컨테이너 없음 | `docker run ...`으로 생성 |

정상 예시:

```text
CONTAINER ID   IMAGE                   STATUS              PORTS                                         NAMES
c41e4b94a8dc   eclipse-mosquitto:2.0   Up About a minute   0.0.0.0:1883->1883/tcp, [::]:1883->1883/tcp   dev-mqtt
```

의미:

```text
STATUS=Up
  컨테이너가 실행 중

0.0.0.0:1883->1883/tcp
  호스트의 1883 포트가 컨테이너의 1883 포트로 연결됨
```

`0.0.0.0`으로 열려 있으면 같은 네트워크의 Jetson이 노트북 IP로 접근할 수 있다.

`sudo lsof -i :1883`을 실행했을 때 다음처럼 두 줄이 보일 수 있다.

```text
docker-pr ... IPv4 ... TCP *:1883 (LISTEN)
docker-pr ... IPv6 ... TCP *:1883 (LISTEN)
```

이것은 같은 `1883` 포트를 IPv4와 IPv6 양쪽에서 받을 수 있게 열어둔 상태다.

```text
IPv4 예:
  10.92.221.4
  192.168.0.23
  127.0.0.1

IPv6 예:
  2001:e60:210b:aac0:f9c3:e67f:cc84:3073
  ::1
```

Jetson에서 노트북 broker에 붙을 때 보통 사용하는 `10.92.221.4:1883` 같은 주소는 IPv4다. 반면 어떤 환경에서는 `localhost`가 IPv6의 `::1`로 먼저 해석될 수도 있다. Docker는 어느 쪽으로 접속하든 컨테이너의 `1883` 포트로 전달할 수 있도록 IPv4/IPv6 양쪽 포트를 열어둘 수 있다.

즉 아래 두 줄은 포트 충돌이 아니라, Docker가 IPv4 접속과 IPv6 접속을 모두 받을 준비가 되어 있다는 뜻이다.

```text
IPv4 TCP *:1883
IPv6 TCP *:1883
```

이미 실행 중인 컨테이너에 `docker start dev-mqtt`를 다시 실행해도 상태는 크게 바뀌지 않는다. 이미 켜져 있기 때문이다.

### `docker exec -it ... mosquitto_sub -t ... -v` 의미

```bash
docker exec -it dev-mqtt mosquitto_sub -t 'eco-turtle/#' -v
```

| 항목 | 의미 |
|---|---|
| `docker exec` | 실행 중인 컨테이너 안에서 명령 실행 |
| `-i` | interactive. 입력을 열어둠 |
| `-t` | TTY 할당. 터미널처럼 실행 |
| `-it` | `-i`와 `-t`를 합친 Docker 옵션 |
| `dev-mqtt` | 명령을 실행할 컨테이너 이름 |
| `mosquitto_sub` | MQTT subscribe 명령 |
| `-t 'eco-turtle/#'` | 구독할 MQTT topic |
| `#` | MQTT wildcard. 하위 topic 전체 구독 |
| `-v` | topic과 payload를 함께 출력 |

주의:

```text
docker exec -it 의 -t = Docker 옵션
mosquitto_sub -t 의 -t = MQTT topic 옵션
```

### publish/subscribe round-trip 확인

subscribe 창:

```bash
docker exec -it dev-mqtt mosquitto_sub -t 'eco-turtle/#' -v
```

다른 터미널에서 publish:

```bash
docker exec dev-mqtt mosquitto_pub -t 'eco-turtle/test' -m 'hello'
```

subscribe 창 기대 출력:

```text
eco-turtle/test hello
```

이 출력이 보이면 노트북 Docker mosquitto dev broker는 정상 동작하는 상태다.

## 실제 perception 파이프라인과 연결

실제 탐지와 함께 테스트할 때는 다음 흐름이 모두 켜져 있어야 한다.

```text
RealSense camera
  -> realsense_3d_publisher
  -> /detected_objects
  -> detection_transformer
  -> /detected_objects_map
  -> trash_aggregator
  -> /confirmed_trash
  -> trash_event_bridge
  -> MQTT
```

## Phase 2 완료 기준

- `trash_event_bridge.py`가 추가되어 있다.
- `ros2 run trashbot_mqtt_bridge trash_event_bridge`로 실행 가능하다.
- `/confirmed_trash`의 `TRASH_TYPE:trash_id`를 파싱할 수 있다.
- `trash_detected` payload를 생성한다.
- dev broker에서 `eco-turtle/robots/{robot_id}/events` 메시지를 확인할 수 있다.
- 같은 `trash_id`는 중복 publish하지 않는다.

## 다음 Phase 예정

Phase 3에서는 로봇 생존/상태 보고를 붙인다.

예상 작업:

- `heartbeat` 주기 publish
- `robot_status` publish
- 로봇 상태 기본값 관리
- MQTT 연결 오류 시 `error_report` 확장 검토
