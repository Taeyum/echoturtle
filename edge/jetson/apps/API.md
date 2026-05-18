# Jetson 로봇 제어 API

## 엔드포인트

```text
조작 페이지: http://<jetson-ip>:8080
WebSocket:   ws://<jetson-ip>:8765
```

## 메시지 방향

```text
browser -> server: control
browser -> server: heartbeat
browser -> server: speaker
server  -> browser: telemetry
server  -> browser: speaker_ack
```

## 제어

브라우저에서 서버로 보내는 모터/서보 명령이다.

서버는 연결별 마지막 control `seq`를 기억한다. 새로 받은 control의 `seq`가 마지막 적용 `seq`보다 작거나 같으면 해당 명령은 무시한다. 즉 같은 연결 안에서는 가장 최신 control만 실제 모터/서보에 반영된다.

```json
{
  "type": "control",
  "seq": 12,
  "timestamp": 1710000000000,
  "drive": {
    "left": 0.35,
    "right": 0.35
  },
  "head": {
    "x": 0.0,
    "y": 0.0
  },
  "front_left": {
    "x": 0.0,
    "y": 0.0
  },
  "front_right": {
    "x": 0.0,
    "y": 0.0
  },
  "rear_left": {
    "x": 0.0
  },
  "rear_right": {
    "x": 0.0
  }
}
```

### 제어 필드

```text
type                 "control"
seq                  browser 쪽 단조 증가 정수
timestamp            millisecond 단위 browser timestamp
drive.left           left motor speed, -1.0 ~ 1.0
drive.right          right motor speed, -1.0 ~ 1.0
head.x               head x normalized servo 값, -1.0 ~ 1.0
head.y               head y normalized servo 값, -1.0 ~ 1.0
front_left.x         front-left x servo normalized 값, -1.0 ~ 1.0
front_left.y         front-left y servo normalized 값, -1.0 ~ 1.0
front_right.x        front-right x servo normalized 값, -1.0 ~ 1.0
front_right.y        front-right y servo normalized 값, -1.0 ~ 1.0
rear_left.x          rear-left x servo normalized 값, -1.0 ~ 1.0
rear_right.x         rear-right x servo normalized 값, -1.0 ~ 1.0
```

Servo normalized value는 서버 service에서 각도로 변환된다.

```text
-1.0 -> 0 deg
 0.0 -> 90 deg
 1.0 -> 180 deg
```

추가로 어떤 서보 필드를 반전할지는 `robots/*.yaml -> control.servo.invert_fields`로 설정한다.

## 웹 전용 제한값

현재 DC/servo 제한값은 로봇 설정이나 서버 상태에 저장하지 않고 브라우저에서만 반영한다.

브라우저는 사용자가 조작한 원본 값을 그대로 보내지 않고, 아래 제한을 적용한 뒤 `control` payload를 만든다. 따라서 서버 API 입장에서는 여전히 `drive.left/right`와 servo normalized 값만 받는다.

### DC 모터 제한

```text
max_forward_speed  0.1 ~ 1.0, 기본값 0.5
max_reverse_speed  0.1 ~ 1.0, 기본값 0.5
max_turn_speed     0.1 ~ 1.0, 기본값 0.5
```

브라우저는 좌우 모터 값을 forward/turn 성분으로 분해하고, 각 성분에 제한을 적용한 뒤 다시 left/right 값으로 합성한다.

### 서보 제한

각 servo field는 angle 기준 제한을 가진다.

```text
min   0 ~ 180 deg, 기본값 45
max   0 ~ 180 deg, 기본값 135
home  0 ~ 180 deg, 기본값 90
```

`home`은 기본적으로 `min`과 `max`의 중앙값이다. 현재 기본 min/max가 `45/135`이므로 기본 home은 `90`이다.

브라우저는 servo normalized 값을 angle로 변환한 뒤 min/max로 제한하고, 다시 normalized 값으로 변환해서 서버에 보낸다.

웹 UI에서 min/max는 각 서보별 0~180도 범위 슬라이더로 표현한다.

```text
left thumb   min
right thumb  max
```

현재 제어값은 2축 세트인 `head`, `front_left`, `front_right`는 사각 조이스틱으로 조작하고, 단일축인 `rear_left_x`, `rear_right_x`는 슬라이더로 조작한다. `home`은 같은 행의 숫자 입력과 Home 버튼으로 제어한다.

### 미러 모드

Mirror mode가 켜져 있으면 좌우 servo 조작과 설정 변경이 동시에 적용된다. X축 좌우 쌍은 값이 반전된다.

```text
front_left_x  <-> front_right_x  inverted
front_left_y  <-> front_right_y  same direction
rear_left_x   <-> rear_right_x   inverted
```

X축 angle 제한은 180도를 기준으로 반사된다. 예를 들어 left X가 `min=40`, `max=130`, `home=80`이면 right X는 `min=50`, `max=140`, `home=100`이 된다.

## 하트비트

브라우저에서 서버로 1초마다 보낸다.

서버는 `robots/*.yaml -> runtime.watchdog.heartbeat_timeout_s` 동안 같은 연결에서 `control` 또는 `heartbeat`를 받지 못하면 fallback으로 `stop_all()`을 실행한다.

```json
{
  "type": "heartbeat",
  "timestamp": 1710000001000,
  "last_control_seq": 12,
  "fallback_timeout_ms": 2000
}
```

## 스피커

브라우저에서 Bluetooth speaker 상태 조회/연결/`wav` 재생 요청을 보낼 수 있다.

`play_wav`는 queue를 쌓지 않고 최신 요청 우선으로 동작한다. 새 요청이 오면 현재 재생 중인 음원은 중단되고 새 요청 음원을 재생한다.

### 스피커 명령

```json
{
  "type": "speaker",
  "timestamp": 1710000002000,
  "action": "connect",
  "pair": false,
  "set_default_sink": true
}
```

```json
{
  "type": "speaker",
  "timestamp": 1710000002500,
  "action": "play_wav",
  "sound_path": "trick/lol_win.wav",
  "warmup": true
}
```

`play_wav.sound_path`는 `audio.sounds_root` 내부 상대 경로만 허용한다.

### 스피커 응답

```json
{
  "type": "speaker_ack",
  "action": "play_wav",
  "ok": true,
  "speaker": {
    "status": "ok",
    "error": null,
    "device_name": "M1",
    "device_mac": "41:42:B9:9E:7E:45",
    "sounds_root": "/home/jetson/S14P31C205/edge/jetson/configs/sounds",
    "available_wavs": [
      "trick/lol_win.wav",
      "correct/correct.wav"
    ],
    "paired": true,
    "trusted": true,
    "connected": true,
    "last_played_wav": "correct/correct.wav"
  }
}
```

재생이 실제로 끝나면 서버는 `action: "play_wav_done"` ack를 추가로 보낸다.

## 텔레메트리

서버에서 브라우저로 `runtime.telemetry.publish_interval_s` 주기로 push한다.

각 센서는 `status`를 가진다.

```text
ok        sensor 읽기 성공
error     sensor 읽기 실패. error에 이유 포함
disabled  환경 변수로 비활성화됨
```

서버는 각 드라이버가 받을 수 있는 값을 가능한 한 모두 싣는다. 센서 값이 추가되면 telemetry payload에도 그대로 추가하는 것을 원칙으로 한다.

```json
{
  "type": "telemetry",
  "timestamp": 1710000001500,
  "imu": {
    "status": "ok",
    "acceleration": [0.0, 0.0, 9.8],
    "gyro": [0.0, 0.0, 0.0],
    "magnetic": [0.0, 0.0, 0.0],
    "quaternion": [0.0, 0.0, 0.0, 1.0]
  },
  "gps": {
    "status": "ok",
    "sentence_type": "TPV",
    "latitude": 37.0,
    "longitude": 127.0,
    "fix_quality": 3,
    "satellites": 8,
    "hdop": 0.9,
    "altitude_m": 25.3,
    "speed_knots": 0.0,
    "speed_kph": 0.0,
    "course_deg": 180.0,
    "time_utc": "2026-04-26T00:00:00.000Z",
    "date_utc": null,
    "raw": "{\"class\":\"TPV\"}"
  },
  "encoder": {
    "status": "ok",
    "left": {
      "count": 120,
      "state": 3,
      "invalid_transitions": 0
    },
    "right": {
      "count": 118,
      "state": 1,
      "invalid_transitions": 0
    }
  },
  "speaker": {
    "status": "ok",
    "error": null,
    "device_name": "M1",
    "device_mac": "41:42:B9:9E:7E:45",
    "sounds_root": "/home/jetson/S14P31C205/edge/jetson/configs/sounds",
    "available_wavs": ["trick/lol_win.wav"],
    "paired": true,
    "trusted": true,
    "connected": true
  }
}
```

## 텔레메트리 환경 변수

```bash
TELEMETRY_IMU=1
TELEMETRY_GPS=1
TELEMETRY_ENCODER=1
```

비활성화 예시:

```bash
TELEMETRY_IMU=0 TELEMETRY_GPS=0 TELEMETRY_ENCODER=1 sudo .venv/bin/python jetson/apps/server.py
```

`TELEMETRY_*`를 지정하지 않으면 `robots/*.yaml -> telemetry.*.enabled`를 사용한다.

## 제어 환경 변수

PCA9685 서보 보드가 없거나 I2C `0x40` 장치가 잡히지 않는 환경에서 모터 조종만 실행하려면 서보 초기화를 끈다.

```bash
CONTROL_SERVO=0
```

모터 전용 실행 예시:

```bash
CONTROL_SERVO=0 TELEMETRY_IMU=0 TELEMETRY_GPS=0 TELEMETRY_ENCODER=0 sudo -E .venv/bin/python jetson/apps/server.py
```
