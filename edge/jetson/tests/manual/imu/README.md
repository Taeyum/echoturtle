# imu

`BNO085` IMU를 Jetson host 환경에서 직접 읽어보는 수동 테스트 디렉터리다.

현재 단계의 목표는 `ROS` 없이 콘솔에서 아래 값이 보이는지 확인하는 것이다.

실시간 관측 자체는 운영용 콘솔 앱을 사용하지만, 이 문서는 그 앱으로 수행하는 수동 검증 절차를 설명한다.

- `accel`
- `gyro`
- `mag`
- `quat`

## Wiring

배선 설명은 [wiring.md](/home/jetson/S14P31C205/edge/jetson/docs/hardware/wiring.md) 를 참고하고, 실제 코드에서 쓰는 고정 핀 값의 원본은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py) 를 기준으로 한다.

값을 바꿔야 하면 문서보다 `pins.py`를 먼저 수정한다.

현재 기본값:

- Linux I2C bus: `1`
- I2C address: `0x4B`
- Jetson pins: `17/27/28/30`

## Environment

```bash
source .venv/bin/activate
pip install --upgrade pip
pip install adafruit-blinka adafruit-circuitpython-bno08x adafruit-extended-bus pyserial smbus2
```

필요하면 시스템 패키지도 설치한다.

```bash
sudo apt update
sudo apt install -y python3-pip python3-dev python3-venv python3-smbus i2c-tools
```

## Run

```bash
source .venv/bin/activate
python jetson/apps/bno085_console.py
```

## Success Criteria

- `opened BNO085 over I2C bus=1 address=0x4b`
- 이후 줄마다 `accel`, `gyro`, `mag`, `quat` 출력
- 센서를 움직이면 값이 실제로 변함
- `Ctrl+C` 전까지 계속 출력
