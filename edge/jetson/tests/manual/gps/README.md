# gps

UART NMEA GPS 모듈을 Jetson host 환경에서 직접 읽어보는 수동 테스트 디렉터리다.

현재 단계의 목표는 `ROS` 없이 콘솔에서 아래 값이 보이는지 확인하는 것이다.

- `lat`
- `lon`
- `fix`
- `sats`
- `speed_kph`

## Wiring

배선 설명은 [wiring.md](/home/jetson/S14P31C205/edge/jetson/docs/hardware/wiring.md) 를 참고하고, 실제 코드에서 쓰는 고정 핀 값의 원본은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py) 를 기준으로 한다.

값을 바꿔야 하면 문서보다 `pins.py`를 먼저 수정한다.

현재 기본값:

- Linux UART port: `/dev/ttyTHS1`
- Baud rate: `9600`
- Jetson TX: `Pin 8`
- Jetson RX: `Pin 10`

## Environment

```bash
source .venv/bin/activate
pip install --upgrade pip
pip install pyserial
```

필요하면 시스템 패키지도 설치한다.

```bash
sudo apt update
sudo apt install -y python3-pip python3-dev python3-venv
```

## Run

```bash
source .venv/bin/activate
python jetson/apps/gps_console.py
```

필요하면 포트나 baud를 바꿔 실행한다.

```bash
python jetson/apps/gps_console.py --port /dev/ttyUSB0 --baud 115200
```

## Success Criteria

- `opened GPS over UART port=... baud=...`
- 이후 줄마다 `type`, `lat`, `lon` 과 fix 관련 값 출력
- 실외 또는 창가에서 시간이 지나면 `fix`, `sats` 값이 잡히고 좌표가 실제 위치 근처로 변함
- `Ctrl+C` 전까지 계속 출력
