# Duri Remote Teleop and Sensor Monitoring Guide

## 목적

- `S14P31C205-1255` Story의 실환경 원격 검증 절차를 정리한다.
- Jetson은 Duri에 붙어 ROS 2 topic을 publish하고, 노트북은 같은 네트워크에서 topic을 받아 모니터링/제어한다.
- 이 단계는 Nav2 실환경 주행 전에 `/cmd_vel`, `/odom`, `/imu/data`, camera, TF, timestamp가 같은 ROS 2 graph에서 안정적으로 보이는지 확인하는 준비 단계다.

## Jira 범위

| Jira | 범위 | 산출물 |
| --- | --- | --- |
| `S14P31C205-1256` | Jetson-노트북 ROS 2 network discovery 및 topic 수신 검증 | `check_ros2_network_discovery.sh` 출력 |
| `S14P31C205-1257` | Duri 원격 teleop script 작성 및 `/cmd_vel` 제어 검증 | `teleop_duri_keyboard.py` |
| `S14P31C205-1258` | Duri 실제 sensor topic/TF/timestamp 상태 점검 | `capture_duri_sensor_state.sh` 출력 |
| `S14P31C205-1259` | 원격 teleop 기반 저속 주행 smoke test 및 증빙 정리 | 저속 주행 전/중/후 topic/TF 로그 |

## 공통 환경

Jetson과 노트북에서 같은 값을 사용한다.

```bash
source /opt/ros/humble/setup.bash
export ROS_DOMAIN_ID=14
```

워크스페이스를 사용하는 터미널에서는 추가로 source한다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source install/setup.bash
```

## 1. Jetson 쪽 네트워크 확인

Jetson에서 실행한다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205
source /opt/ros/humble/setup.bash
export ROS_DOMAIN_ID=14

OUT=edge/jetson/assets/$(date +%F)_duri_remote_teleop_sensor_check/jetson_network
edge/jetson/scripts/check_ros2_network_discovery.sh "$OUT"
```

노트북 IP를 알고 있으면 두 번째 인자로 ping 대상도 넘긴다.

```bash
edge/jetson/scripts/check_ros2_network_discovery.sh "$OUT" <LAPTOP_IP>
```

## 2. 노트북 쪽 discovery 확인

노트북에서 같은 `ROS_DOMAIN_ID`로 실행한다.

```bash
source /opt/ros/humble/setup.bash
export ROS_DOMAIN_ID=14

OUT=/tmp/duri_remote_teleop_sensor_check/laptop_network
/home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/scripts/check_ros2_network_discovery.sh "$OUT" <JETSON_IP>
```

성공 기준:

- 노트북에서 Jetson이 publish하는 `/odom`, `/imu/data`, `/camera/...`, `/tf`가 보인다.
- `ros2 topic hz`가 timeout 없이 샘플을 받는다.
- Jetson과 노트북의 `ROS_DOMAIN_ID`가 같다.

## 3. Duri 센서 상태 저장

Jetson 또는 노트북에서 실행한다. 노트북에서 실행하면 실제 원격 수신 검증 증빙이 된다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205
source /opt/ros/humble/setup.bash
export ROS_DOMAIN_ID=14

OUT=edge/jetson/assets/$(date +%F)_duri_remote_teleop_sensor_check/sensor_state
edge/jetson/scripts/capture_duri_sensor_state.sh "$OUT"
```

성공 기준:

- `/odom` sample이 들어온다.
- `odom -> base_footprint` TF가 들어온다.
- `/imu/data`가 있으면 sample과 hz가 기록된다.
- color/depth image 또는 pointcloud topic이 보인다.

## 4. Duri 원격 teleop

노트북에서 실행한다. 키 입력은 이 터미널에 포커스를 둔 상태에서 한다.

```bash
cd /home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID=14

python3 src/trashbot_description/scripts/teleop_duri_keyboard.py \
  --cmd-vel-topic /cmd_vel \
  --rate 60 \
  --linear-speed 0.08 \
  --angular-speed 0.35 \
  --linear-accel 0.10 \
  --angular-accel 0.30 \
  --key-timeout 0.8
```

기본 조작:

```text
w / up        전진
s / down      후진
a / left      왼쪽 회전
d / right     오른쪽 회전
space, x, k   정지
Ctrl-C, Esc   정지 후 종료
```

## 5. 저속 주행 smoke test 증빙

주행 전:

```bash
OUT=edge/jetson/assets/$(date +%F)_duri_remote_teleop_sensor_check
mkdir -p "$OUT"
ros2 topic echo /odom --once > "$OUT/01_odom_before_teleop.txt"
ros2 run tf2_ros tf2_echo odom base_footprint > "$OUT/02_tf_before_teleop.txt"
```

주행 중:

```bash
timeout 5 ros2 topic echo /cmd_vel > "$OUT/03_cmd_vel_during_teleop.txt"
timeout 5 ros2 topic echo /odom > "$OUT/04_odom_during_teleop.txt"
```

주행 후:

```bash
ros2 topic echo /odom --once > "$OUT/05_odom_after_teleop.txt"
ros2 topic list -t | sort > "$OUT/06_topic_list_after_teleop.txt"
ros2 node list | sort > "$OUT/07_node_list_after_teleop.txt"
edge/jetson/scripts/capture_duri_sensor_state.sh "$OUT/08_sensor_state_after_teleop"
```

성공 기준:

- `/cmd_vel`에 0이 아닌 `linear.x` 또는 `angular.z`가 기록된다.
- `/odom` pose가 주행 전/후로 변한다.
- `odom -> base_footprint` TF가 끊기지 않는다.
- 원격 노트북에서 위 topic을 수신할 수 있다.

## 주의

- `ROS_DOMAIN_ID`가 Jetson과 노트북에서 다르면 topic 이름이 같아도 서로 보이지 않는다.
- 실제 로봇에서는 첫 검증 속도를 Gazebo보다 낮게 둔다. 이 문서의 기본값은 `linear=0.08 m/s`, `angular=0.35 rad/s`다.
- Nav2 실환경 검증으로 넘어가기 전에 이 문서의 `/cmd_vel`, `/odom`, TF, sensor topic 증빙을 먼저 확보한다.
