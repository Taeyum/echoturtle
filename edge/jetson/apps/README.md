# 앱

운영 중에 계속 띄워두는 Jetson 런타임 프로세스를 두는 디렉터리다.

## 역할

- 로봇 제어 서버처럼 장시간 실행되는 프로세스를 둔다
- 하드웨어를 실제로 사용하지만, 배선 검증 로직이나 GPIO 정책은 `libs/`에 의존한다
- 센서/하드웨어 동작 확인용 콘솔과 수동 검증 절차는 `jetson/tests/manual/`에 둔다

## 예시

- `server.py`: 주행/서보 제어 WebSocket 서버와 로컬 조작 웹
- `web/`: `server.py`가 서빙하는 브라우저 조작 페이지

## 실행

```bash
.venv/bin/python jetson/apps/server.py
```

- WebSocket: `ws://<jetson-ip>:8765`
- 조작 페이지: `http://<jetson-ip>:8080`
- API 문서: [API.md](/home/jetson/S14P31C205/edge/jetson/apps/API.md)
- Control payload는 조작 이벤트가 있을 때만 `seq`를 붙여 전송하고, heartbeat는 1초마다 전송한다.
- 서버는 연결별 마지막 control `seq`보다 오래된 명령을 무시하고 최신 명령만 반영한다.
- 서버는 `robot profile`의 `runtime.watchdog` 값을 기준으로 heartbeat timeout 시 `stop_all()`을 실행한다.
- 서버는 `runtime.telemetry.publish_interval_s` 주기로 telemetry를 브라우저로 push하고, 마지막 적용 actuator 속도/서보 각도와 웹 조작 제한값을 함께 보낸다.
- 웹 패널에서 Bluetooth speaker 상태 조회, 연결, WAV 재생 명령을 보낼 수 있다.
- telemetry 계층은 IMU와 encoder를 별도 process에서 읽어 GPIO 충돌 가능성을 낮춘다.

기본 host/port는 `robots/*.yaml -> runtime.server`에서 설정하며, 환경 변수로 override할 수 있다.

```bash
HOST=0.0.0.0 PORT=8765 WEB_PORT=8080 .venv/bin/python jetson/apps/server.py
```

다른 robot selector/profile YAML을 임시로 사용할 때는 `ROBOT_CONFIG`를 지정한다.

```bash
ROBOT_CONFIG=jetson/configs/robots/robot_a.yaml .venv/bin/python jetson/apps/server.py
```

센서 모니터링은 환경 변수로 끌 수 있다.

```bash
TELEMETRY_IMU=0 TELEMETRY_GPS=0 TELEMETRY_ENCODER=1 .venv/bin/python jetson/apps/server.py
```

서보 보드(PCA9685)가 연결되지 않은 상태에서 모터 조종만 필요하면 서보 초기화를 끌 수 있다.

```bash
CONTROL_SERVO=0 TELEMETRY_IMU=0 TELEMETRY_GPS=0 TELEMETRY_ENCODER=0 .venv/bin/python jetson/apps/server.py
```

권한 설정이 아직 없는 환경에서는 GPIO 접근 또는 일부 장치 접근이 실패할 수 있다.
그 경우에만 `sudo` 실행을 임시로 사용하고, 운영에서는 사용자 권한 그룹/udev 설정으로 해결하는 것을 권장한다.
