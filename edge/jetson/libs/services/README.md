# services

`services`는 앱과 하드웨어 제어 라이브러리 사이에 있는 use-case 계층이다.

`jetson/libs/control`이 모터, 서보, 센서, 릴레이 같은 장치를 직접 다루는 낮은 수준의 API라면,
`services`는 운영 앱이 호출할 수 있는 로봇 기능 단위의 API를 제공한다. WebSocket 서버, ROS2 노드,
CLI 앱은 이 계층을 통해 명령 파싱, 상태 수집, 안전 정지, 장치 조립 정책을 공유한다.

## Structure

```text
jetson/libs/services/
  README.md
  __init__.py

  control/
    __init__.py
    commands.py
    drive_service.py
    controller_factory.py

  telemetry/
    __init__.py
    sensor_service.py
    state_snapshot.py

  safety/
    __init__.py
    watchdog.py
    emergency_stop.py

  audio/
    __init__.py
    speaker_service.py
    sound_catalog.py

  power/
    __init__.py
    relay_service.py

  localization/
    __init__.py
    gps_service.py
    pose_estimator.py

  diagnostics/
    __init__.py
    health_service.py
    hardware_check.py
```

초기에는 필요한 파일부터 만든다. 위 구조는 목표 형태이며, 비어 있는 모듈을 한꺼번에 늘리기보다
`apps/server.py`에서 실제로 분리되는 책임부터 추가한다. 현재는 `control/` 서비스부터 구현되어 있다.

## Service Purposes

### `control/`

로봇의 액추에이터 제어 use-case를 담당한다.

- WebSocket, ROS2, CLI 등 외부 입력 형식에서 들어온 제어 명령을 내부 명령 모델로 변환한다.
- normalized input, 예를 들어 `-1.0`부터 `1.0` 사이 값을 모터 속도와 서보 각도로 변환한다.
- `CombinedDriveController`, `ServoDriveController`, `MDD10AController` 같은 `control` 계층 객체를 조립하고 호출한다.
- 연결 종료, 앱 종료, 에러 발생 시 모터 정지와 서보 home 같은 actuator cleanup 정책을 제공한다.

현재 `jetson/apps/server.py`의 `MotorCommand`, `ServoCommand`, `ControlCommand`,
`ControlHandler`, `build_controller()`가 이 영역으로 이동하기 좋은 후보이다.

### `telemetry/`

센서와 내부 상태를 앱이 소비하기 쉬운 snapshot 형태로 모으는 계층이다.

- IMU, encoder, GPS 같은 드라이버 값을 주기적으로 읽는다.
- IMU(Blinka)와 encoder(Jetson.GPIO)는 충돌 가능성이 있어서 필요하면 process를 분리해 읽는다.
- 센서별 raw sample을 timestamp가 있는 로봇 상태 snapshot으로 합친다.
- WebSocket publish, ROS2 topic publish, integration test logger가 같은 상태 모델을 쓰게 한다.
- 센서가 없는 로봇 프로파일에서도 비활성 상태를 일관된 형태로 표현한다.

`control/drivers/bno085.py`, `encoder.py`, `gps.py`를 직접 앱에서 조립하지 않고 이 계층을 통하게 한다.

### `safety/`

로봇 동작을 멈추거나 제한해야 하는 공통 정책을 담당한다.

- command timeout watchdog을 관리한다.
- 통신 끊김, sensor stale, 앱 종료, 예외 발생 시 안전 정지 절차를 실행한다.
- emergency stop 상태를 중앙에서 기록하고 다른 서비스가 확인할 수 있게 한다.
- 속도 제한, 서보 각도 제한, capability 기반 동작 차단 같은 정책을 둔다.

하드웨어 드라이버가 개별적으로 stop 기능을 제공하더라도, 언제 어떤 순서로 멈출지는 이 계층의 책임이다.

### `audio/`

블루투스 스피커와 효과음 재생 use-case를 담당한다.

- `configs/sounds.yaml`과 `configs/sounds/` 파일을 sound catalog로 로딩한다.
- 이름이나 이벤트 기반으로 사운드를 재생한다.
- Bluetooth speaker 연결 상태 확인과 reconnect 정책을 제공한다.
- 앱은 파일 경로나 `bluetoothctl` 세부 명령을 직접 알지 않는다.

`control/drivers/bluetooth_speaker.py`는 장치 드라이버로 남기고, 재생 시나리오는 이 계층에 둔다.

### `power/`

릴레이처럼 전원 또는 단순 on/off 출력을 다루는 use-case를 담당한다.

- relay on/off/toggle을 로봇 기능 이름 기준으로 제공한다.
- active-low 같은 핀 레벨 세부사항을 앱에서 숨긴다.
- robot profile capability에 따라 없는 릴레이를 안전하게 비활성화한다.

초기에는 `RelayDriver`를 감싸는 얇은 서비스로 충분하다.

### `localization/`

로봇 위치와 자세 추정에 가까운 use-case를 담당한다.

- GPS sample을 로봇 위치 상태로 변환한다.
- encoder, IMU, GPS를 함께 사용하는 pose 추정 로직이 생기면 이곳에 둔다.
- 지도, 경로, waypoint와 연결되는 로직이 생겨도 앱이 센서 드라이버를 직접 다루지 않게 한다.

단순 GPS 모니터링은 `telemetry`에 둘 수 있지만, 위치 추정이나 navigation 의미가 붙으면 이 계층으로 올린다.

### `diagnostics/`

운영 전/중 하드웨어와 서비스 상태를 점검하는 use-case를 담당한다.

- 드라이버 setup 가능 여부, 센서 연결 상태, speaker 연결 상태, GPIO 준비 상태를 점검한다.
- 사람이 읽기 좋은 health report와 앱이 처리하기 좋은 structured result를 함께 제공한다.
- manual test와 integration monitor가 중복 점검 코드를 만들지 않게 한다.

수동 테스트 자체는 `jetson/tests/manual/`에 남기고, 반복 가능한 점검 로직만 서비스로 승격한다.

## Boundaries

- `services`는 앱 프로토콜에 종속되지 않는다. WebSocket message shape, ROS2 message type, CLI argument parsing은 `apps/` 또는 ROS2 package에 둔다.
- `services`는 하드웨어 핀을 직접 hard-code하지 않는다. 핀 원본은 `jetson/configs/hardware/pins.py`이고, 로봇 선택은 `jetson/libs/config`를 통한다.
- `services`는 GPIO setup/cleanup을 직접 구현하지 않는다. GPIO 정책은 `jetson/libs/control/drivers/_gpio_runtime.py`가 담당한다.
- `services`는 장시간 실행 loop를 가질 수 있지만, 프로세스 lifetime 자체는 `apps/`가 관리한다.
- `services`의 공개 API는 가능한 dataclass 기반 command/result 모델로 둔다. 앱은 dict를 파싱한 뒤 typed command를 넘긴다.

## First Migration Target

첫 번째 분리 대상은 `jetson/apps/server.py`의 제어 path이다. 원본은 임시 비교용으로
`jetson/apps/_server.py`에 보존한다.

1. `control/commands.py`
   - `MotorCommand`
   - `ServoCommand`
   - `ControlCommand`
   - WebSocket JSON을 decode한 뒤의 dict payload를 typed command로 변환한다.

2. `control/controller_factory.py`
   - `build_combined_drive_controller()`
   - `HARDWARE_PINS`에서 `CombinedDriveConfig`를 만드는 조립 로직

3. `control/drive_service.py`
   - 기존 `ControlHandler`의 핵심 로직에서 transport를 제외한 부분
   - command 적용, servo angle 변환, stop_all 정책

이렇게 나누면 `apps/server.py`는 네트워크 연결과 프로세스 lifecycle만 담당하게 된다.
