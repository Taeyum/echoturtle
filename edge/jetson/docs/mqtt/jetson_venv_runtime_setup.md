# Jetson Python Venv and ROS2 Runtime Setup

날짜: 2026-05-16  
범위: Jetson ROS2 workspace  
대상: `trashbot_mqtt_bridge`, `trashbot_perception`

## 목표

이 문서는 Jetson에서 ROS2 노드를 실행할 때 필요한 Python 가상환경을 만들고, ROS2 workspace와 함께 사용하는 방법을 정리한다.

MQTT bridge는 ROS2 노드이지만 내부에서 Python 패키지인 `paho-mqtt`를 사용한다. 그래서 ROS2 환경만 source하면 안 되고, Python 가상환경도 함께 활성화해야 한다.

```text
ROS2 환경:
  rclpy, vision_msgs, ros2 run, workspace install package

Python venv:
  paho-mqtt, ultralytics 등 pip 패키지
```

즉 Jetson에서 `trash_event_bridge`를 실행하려면 다음 세 가지가 모두 준비되어야 한다.

```text
1. ROS2 Humble 기본 환경
2. colcon build 된 ros2_ws install 환경
3. edge/requirements.txt가 설치된 Python venv
```

## 왜 venv가 필요한가?

ROS2 패키지 자체는 `colcon build`로 빌드된다. 하지만 Python 코드 안에서 import하는 외부 라이브러리는 별도로 설치되어 있어야 한다.

예를 들어 MQTT bridge는 다음 라이브러리를 사용한다.

```python
import paho.mqtt.client
```

이 라이브러리가 Jetson Python 환경에 없으면 노드 실행 시 다음 에러가 난다.

```text
[trash_event_bridge] 시작 실패: paho-mqtt is required. Install it with `pip3 install paho-mqtt`.
```

그래서 Jetson에는 프로젝트용 Python 가상환경을 만들고, `edge/requirements.txt`를 설치해둔다.

## venv 생성

Jetson에서 한 번만 실행하면 된다.

```bash
cd /home/jetson/S14P31C205/edge/jetson

python3 -m venv --system-site-packages .venv
source .venv/bin/activate

python -m pip install --upgrade pip setuptools wheel
pip install -r /home/jetson/S14P31C205/edge/requirements.txt
```

### `--system-site-packages`를 쓰는 이유

ROS2 Python 패키지인 `rclpy`, `vision_msgs` 등은 보통 시스템 Python 경로에 설치되어 있다.

일반 venv를 만들면 이 시스템 패키지를 못 보는 경우가 있다. 그러면 다음과 같은 에러가 날 수 있다.

```text
ModuleNotFoundError: No module named 'rclpy'
ModuleNotFoundError: No module named 'vision_msgs'
```

`--system-site-packages` 옵션을 붙이면 venv 안에서도 시스템에 설치된 ROS2 Python 패키지를 함께 볼 수 있다.

```text
venv pip 패키지:
  paho-mqtt
  ultralytics

system ROS2 패키지:
  rclpy
  vision_msgs
```

## pip 기본 도구 업그레이드 의미

```bash
python -m pip install --upgrade pip setuptools wheel
```

이 명령은 venv 안의 Python 패키지 설치 도구를 최신 상태로 맞춘다.

| 항목 | 역할 |
|---|---|
| `pip` | Python 패키지를 설치하는 도구 |
| `setuptools` | Python 패키지 빌드/설치에 필요한 기본 도구 |
| `wheel` | 미리 빌드된 Python 패키지 형식을 설치하는 도구 |

쉽게 말하면, 이후 `pip install -r requirements.txt`가 덜 실패하도록 설치 도구를 먼저 정리하는 단계다.

## requirements 설치 확인

`edge/requirements.txt`에는 MQTT bridge에 필요한 `paho-mqtt`가 포함되어 있어야 한다.

```bash
grep paho-mqtt /home/jetson/S14P31C205/edge/requirements.txt
```

기대 출력:

```text
paho-mqtt
```

설치 확인:

```bash
source /home/jetson/S14P31C205/edge/jetson/.venv/bin/activate

python - <<'PY'
import paho.mqtt.client
print("paho-mqtt ok")
PY
```

기대 출력:

```text
paho-mqtt ok
```

## ROS2 workspace 빌드

새 패키지를 가져왔거나 코드가 바뀌었으면 먼저 빌드한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws

source /opt/ros/humble/setup.bash

colcon build --symlink-install --packages-select trashbot_mqtt_bridge trashbot_perception
```

성공 기준:

```text
Finished <<< trashbot_mqtt_bridge
Finished <<< trashbot_perception
Summary: 2 packages finished
```

## 실행할 때 source 순서

터미널을 새로 열 때마다 아래 순서로 실행한다.

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
source /home/jetson/S14P31C205/edge/jetson/.venv/bin/activate
```

각 줄의 의미는 다음과 같다.

| 명령어 | 의미 |
|---|---|
| `source /opt/ros/humble/setup.bash` | ROS2 Humble 기본 명령과 패키지 경로를 불러옴 |
| `source .../ros2_ws/install/setup.bash` | 현재 프로젝트에서 colcon build한 ROS2 패키지를 불러옴 |
| `source .../.venv/bin/activate` | `paho-mqtt` 같은 pip 패키지가 설치된 Python venv를 활성화 |

주의할 점은 `setup.bashsource`처럼 두 명령어가 붙으면 안 된다는 것이다.

잘못된 예:

```bash
source /opt/ros/humble/setup.bashsource /opt/ros/humble/setup.bash
```

올바른 예:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
```

## MQTT bridge 실행 예시

dev broker를 Jetson에서 Docker로 띄운 경우:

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

그 다음 ROS2와 venv를 source하고 bridge를 실행한다.

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
source /home/jetson/S14P31C205/edge/jetson/.venv/bin/activate

ros2 run trashbot_mqtt_bridge trash_event_bridge
```

launch 파일로 실행할 수도 있다.

```bash
ros2 launch trashbot_mqtt_bridge trash_event_bridge.launch.py
```

## 자주 나는 에러

### `install/setup.bash: No such file or directory`

의미:

```text
ros2_ws가 아직 colcon build 되지 않았거나, 경로가 틀림
```

해결:

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_mqtt_bridge trashbot_perception
source install/setup.bash
```

### `Package 'trashbot_mqtt_bridge' not found`

의미:

```text
workspace install 환경을 source하지 않았거나, 패키지를 아직 build하지 않음
```

해결:

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
colcon build --symlink-install --packages-select trashbot_mqtt_bridge
source install/setup.bash
ros2 pkg executables trashbot_mqtt_bridge
```

기대 출력:

```text
trashbot_mqtt_bridge trash_event_bridge
```

### `No module named 'vision_msgs'`

의미:

```text
ROS2 Humble 환경을 제대로 source하지 않았거나, venv가 ROS2 시스템 패키지를 못 보고 있음
```

해결:

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
source /home/jetson/S14P31C205/edge/jetson/.venv/bin/activate
```

venv를 다시 만들 때는 `--system-site-packages`를 붙인다.

```bash
python3 -m venv --system-site-packages .venv
```

### `paho-mqtt is required`

의미:

```text
현재 Python 환경에 paho-mqtt가 설치되어 있지 않음
```

해결:

```bash
source /home/jetson/S14P31C205/edge/jetson/.venv/bin/activate
pip install -r /home/jetson/S14P31C205/edge/requirements.txt
```

또는 임시로 하나만 설치:

```bash
pip install paho-mqtt
```

## 한 번에 실행하는 체크 명령

터미널에서 환경이 제대로 잡혔는지 빠르게 확인한다.

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash
source /home/jetson/S14P31C205/edge/jetson/.venv/bin/activate

which python
python - <<'PY'
import paho.mqtt.client
import rclpy
from vision_msgs.msg import Detection3DArray
print("runtime ok")
PY

ros2 pkg executables trashbot_mqtt_bridge
```

기대 출력:

```text
runtime ok
trashbot_mqtt_bridge trash_event_bridge
```

