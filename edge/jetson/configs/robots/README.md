# 로봇 프로파일

로봇별 설정 프로파일을 두는 디렉터리다.

실제 Jetson 런타임은 `jetson/configs/robot.yaml`을 먼저 읽고, 그 안의 `selected_profile` 값으로 사용할 프로파일을 고른다.

```yaml
selected_profile: default
```

## 구조

```text
jetson/configs/
  robot.yaml
  sounds.yaml
  sounds/
  robots/
    default.yaml
    robot_a.yaml
    robot_b.yaml
```

## 프로파일

- `default.yaml`: 개발 기준 설정. 릴레이와 스피커가 모두 켜져 있다.
- `robot_a.yaml`: 릴레이만 있는 로봇 설정. MSA 등록 ID는 `TURTLE-001`이다.
- `robot_b.yaml`: 스피커만 있는 로봇 설정. MSA 등록 ID는 `TURTLE-002`이다.

로봇을 바꿀 때는 `jetson/configs/robot.yaml`의 `selected_profile`만 바꾼다.

## 로봇별 값

로봇별로 달라질 수 있는 값은 각 프로파일 YAML에 둔다.

- 휠 지름 / 휠베이스
- 모터 속도 제한
- 엔코더 1회전당 카운트
- 서보 트림
- 센서 오프셋 또는 바이어스
- 릴레이 / 스피커 지원 여부
- 로봇별 핀 배치 또는 극성 오버라이드

현재 하드웨어 배선의 기본값은 `jetson/configs/hardware/pins.py`를 기준으로 한다.
핀 배치나 방향 polarity가 로봇마다 달라지면 해당 프로파일에 override 설정을 추가한다.

## 런타임 설정 키

`robots/*.yaml`은 아래 섹션을 공통으로 가진다.

- `runtime.server.host/ws_port/web_port`: 앱 바인딩 주소와 포트
- `runtime.watchdog.heartbeat_timeout_s/interval_s`: 제어 heartbeat 안전 정지 정책
- `runtime.telemetry.publish_interval_s`: WebSocket telemetry push 주기
- `telemetry.imu/gps/encoder`: 센서별 활성화/폴링/호스트/포트/타임아웃 설정
- `telemetry.worker.queue_size/join_timeout_s`: 센서 worker 프로세스 IPC 정책
- `control.motors.left/right.min/max/invert`: 서버가 적용하는 DC 모터별 명령 제한과 반전
- `control.servo.fields.<field>.min/max/home/invert`: 서버가 적용하는 서보별 각도 제한, 홈, 반전
- `control.servo.invert_fields`: normalized 값 반전이 필요한 서보 필드. `fields.<field>.invert`가 있으면 그 값이 우선한다
- `control.servo.normalized_min_angle/normalized_max_angle`: normalized->angle 변환 범위
- `speaker.*`: 블루투스 장치 식별자/볼륨/warmup/timeout
- `audio.*`: sounds 경로, 상태 캐시 TTL, PulseAudio/기본 sink 자동 처리 정책, 재생 프로세스 타이밍

환경 변수는 일부 값만 override한다.

- `HOST`, `PORT`, `WEB_PORT`
- `ROBOT_CONFIG`
- `TELEMETRY_IMU`, `TELEMETRY_GPS`, `TELEMETRY_ENCODER`

## 음원

음원은 기본적으로 `jetson/configs/sounds/` 한 곳에서 관리한다.
행동별 음원 매핑은 `jetson/configs/sounds.yaml`에 둔다.

음원 파일은 로컬 자산으로 보고 git에 올리지 않는다.
`*.mp3`, `*.wav`, `*.ogg`는 `.gitignore`에서 제외한다.

## 수동 테스트

수동 테스트 스크립트는 기본적으로 `jetson/configs/robot.yaml`을 읽는다.

```bash
python3 jetson/tests/manual/speaker/speaker_test.py --test-sound
```

다른 프로파일 selector 파일을 테스트하려면 `--config`를 명시한다.

```bash
python3 jetson/tests/manual/speaker/speaker_test.py \
  --config jetson/configs/robot.yaml \
  --test-sound
```

캘리브레이션 절차를 실행하는 스크립트는 `jetson/tests/manual/` 아래에 둔다.
현재 엔코더 캘리브레이션 스크립트는 `jetson/tests/manual/encoder/encoder_calibration.py`를 사용한다.
