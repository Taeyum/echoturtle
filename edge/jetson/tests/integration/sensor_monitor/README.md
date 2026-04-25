# sensor_monitor

엔코더, IMU, GPS 상태를 한 콘솔 화면에서 동시에 관측하는 통합 모니터다.

각 센서는 별도 process에서 읽고, 메인 process는 최신 상태를 주기적으로 한 화면에 표시한다.
IMU/Blinka와 Jetson.GPIO encoder가 같은 프로세스에서 GPIO chip 접근 방식을 충돌시킬 수 있어서 process 단위로 분리한다.
한 센서가 연결되지 않았거나 실패해도 다른 센서 출력은 계속 갱신된다.

## Usage

기본 실행:

```bash
.venv/bin/python jetson/tests/integration/sensor_monitor/sensor_monitor.py
```

옵션 예시:

```bash
.venv/bin/python jetson/tests/integration/sensor_monitor/sensor_monitor.py --no-gps
```

```bash
.venv/bin/python jetson/tests/integration/sensor_monitor/sensor_monitor.py --poll-encoder --rate 10
```

gpsd 자동 시작을 끄고 싶을 때:

```bash
.venv/bin/python jetson/tests/integration/sensor_monitor/sensor_monitor.py --no-start-gpsd
```

## Sensors

- encoder: 좌/우 count, delta, cps, A/B raw state, invalid transition
- IMU: acceleration, gyro, magnetic, quaternion
- GPS: fix, latitude, longitude, satellites, hdop, altitude, speed, course, UTC time

## Notes

- 엔코더는 Jetson GPIO 접근 권한이 필요하다. 권한 에러가 나면 `sudo`로 다시 실행한다.
- GPS는 gpsd를 통해 읽는다. 연결이 거부되면 모니터가 `systemctl start gpsd`를 한 번 시도하며, 권한이 없거나 실패하면 화면에 실패 이유를 표시한다.
- IMU는 BNO085 I2C/UART 설정이 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py)와 맞아야 한다.
