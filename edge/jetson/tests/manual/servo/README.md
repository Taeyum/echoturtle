# servo

PCA9685를 통해 서보 모터를 수동 시험하는 디렉터리다.

## Default Setup

- Jetson I2C와 PCA9685가 연결되어 있어야 한다
- 서보 전원은 외부 전원을 사용하는 것을 권장한다
- Jetson GND와 서보 전원 GND는 공통이어야 한다

## Usage

기본 실행:

```bash
python3 jetson/tests/manual/servo/servo_test.py
```

현재 `servo_test.py`는 PCA9685 채널 0에 대해 최소 듀티와 최대 듀티를 2초 간격으로 반복 출력하는 단순 점검 스크립트다.
