# Jetson ROS2 워크스페이스

## 목적

이 워크스페이스는 비ROS Jetson Python 런타임과 함께 쓰는 ROS2 패키지를
담는다. ROS/apt 의존성은 이 문서에서 관리하고, pip 런타임 의존성은
저장소 루트의 `requirements.txt`에 둔다.

## 워크스페이스 경로

Jetson에서는 아래 경로를 사용한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
```

다른 스크립트에서 재사용하려면 아래처럼 환경 변수를 둘 수 있다.

```bash
export EDGE_ROOT=/home/jetson/S14P31C205/edge
cd "$EDGE_ROOT/jetson/ros2_ws"
```

## 의존성 구분

비ROS Jetson 스크립트의 Python 런타임 의존성은 아래 파일에 둔다.

```text
/home/jetson/S14P31C205/edge/requirements.txt
```

개발/테스트 전용 Python 의존성은 아래 파일에 둔다.

```text
/home/jetson/S14P31C205/edge/requirements-dev.txt
```

ROS2 패키지와 GUI/시뮬레이션 도구는 apt 의존성이다. 아래 ROS Humble
패키지 이름으로 설치한다.

## 기본 ROS 의존성

```bash
sudo apt update
sudo apt install -y \
  ros-humble-xacro \
  ros-humble-joint-state-publisher \
  ros-humble-joint-state-publisher-gui \
  ros-humble-robot-state-publisher \
  ros-humble-rviz2 \
  ros-humble-tf2-tools
```

## Gazebo와 RTAB-Map 의존성

Mari RGB-D baseline을 실행할 때 RTAB-Map과 image-view 도구를 설치한다.

```bash
sudo apt install -y \
  ros-humble-rtabmap-launch \
  ros-humble-rtabmap-msgs \
  ros-humble-rqt-image-view
```

현재 Mari Gazebo launch는 `gazebo_ros`, `gazebo_plugins` ROS 패키지를 통해
Gazebo Classic을 사용한다. 이 프로젝트에서 확인한 Jetson arm64 Humble apt
저장소에는 `ros-humble-gazebo-ros-pkgs`,
`ros-humble-gazebo-plugins`가 없었다. 패키지 소스가 확인되기 전까지
Gazebo Classic은 선택 기능으로 보고, 필요하면 Gazebo Sim / `ros_gz` 경로로
옮긴다.

## Nav2 의존성

Duri Gazebo Nav2 smoke test를 실행할 때 Nav2와 map server 패키지를 사용한다.

```bash
sudo apt install -y \
  ros-humble-nav2-bringup \
  ros-humble-nav2-map-server \
  ros-humble-nav2-lifecycle-manager \
  ros-humble-nav2-rviz-plugins \
  ros-humble-slam-toolbox
```

## 빌드

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
colcon build --symlink-install \
  --packages-select trashbot_description trashbot_localization trashbot_navigation
source install/setup.bash
```

## 최소 검증

```bash
ros2 pkg prefix trashbot_description
xacro src/trashbot_description/urdf/mari.urdf.xacro > /tmp/mari.urdf
check_urdf /tmp/mari.urdf
ros2 launch trashbot_description display.launch.py \
  model:=/home/jetson/S14P31C205/edge/jetson/ros2_ws/src/trashbot_description/urdf/mari.urdf.xacro
```

## 생성 파일

아래 항목은 생성물이다. 로컬 상태나 권한 문제를 진단할 때 삭제해도 된다.

```text
__pycache__/
*.pyc
jetson/ros2_ws/build/
jetson/ros2_ws/install/
jetson/ros2_ws/log/
.pytest_cache/
```

캐시 디렉터리가 다른 사용자 소유라면, 그 캐시를 만든 권한으로 삭제한 뒤 빌드
또는 테스트 명령을 다시 실행한다.

## Python 테스트 검증

저장소 Python 테스트는 edge 루트에서 실행한다. 현재 shell에서
`/opt/ros/humble/setup.bash`를 source한 경우 pytest plugin autoload를 끈다.
현재 system test에는 ROS launch-testing plugin이 필요하지 않다.

```bash
cd /home/jetson/S14P31C205/edge
PYTHONPATH=/home/jetson/S14P31C205/edge \
PYTEST_DISABLE_PLUGIN_AUTOLOAD=1 \
PYTHONPYCACHEPREFIX=/tmp/edge-pycache \
pytest
```
