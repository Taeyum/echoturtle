# 2026-05-12 Duri Remote Teleop and Sensor Monitoring Check

## 목적

- `S14P31C205-1255` Story의 원격 teleop 및 센서 모니터링 검증 증빙을 보관한다.
- 실제 Jetson-노트북 네트워크에서 실행한 로그는 이 폴더 아래에 `jetson_network/`, `laptop_network/`, `sensor_state/`, `teleop_smoke/`로 나눠 저장한다.

## 관련 Jira

| Jira | 상태 | 증빙 |
| --- | --- | --- |
| `S14P31C205-1256` | 준비됨 | `check_ros2_network_discovery.sh` |
| `S14P31C205-1257` | 준비됨 | `teleop_duri_keyboard.py` |
| `S14P31C205-1258` | 준비됨 | `capture_duri_sensor_state.sh` |
| `S14P31C205-1259` | 실행 대기 | 저속 teleop 전/중/후 로그 |

## 실행 문서

- `edge/jetson/docs/navigation/Duri_Remote_Teleop_Sensor_Monitoring_Guide.md`

## 저장 권장 구조

```text
2026-05-12_duri_remote_teleop_sensor_check/
  README.md
  jetson_network/
  laptop_network/
  sensor_state/
  teleop_smoke/
```

## 판정 기준

- 노트북에서 Jetson의 `/odom`, `/imu/data`, `/camera/...`, `/tf`를 수신한다.
- `teleop_duri_keyboard.py`가 `/cmd_vel`을 publish한다.
- 저속 주행 중 `/odom` pose와 `odom -> base_footprint` TF가 변한다.
- 주행 후 topic/TF가 끊기지 않는다.
