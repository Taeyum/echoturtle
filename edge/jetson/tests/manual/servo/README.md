# servo

PCA9685를 통해 서보 모터를 수동 시험하는 디렉터리다.

## Default Setup

- Jetson I2C와 PCA9685가 연결되어 있어야 한다
- 서보 전원은 외부 전원을 사용하는 것을 권장한다
- Jetson GND와 서보 전원 GND는 공통이어야 한다

## Usage

기본 실행:

```bash
sudo .venv/bin/python jetson/tests/manual/servo/servo_test.py
```

현재 `servo_test.py`는 `ServoDriveController`를 통해 PCA9685 채널 0 서보를 `home -> max -> min` 순서로 반복 점검하는 스크립트다.
