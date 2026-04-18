# motor_servo

DC 모터와 서보 모터를 같은 프로세스에서 동시에 수동 시험하는 디렉터리다.

## 구성

- DC 모터: `jetson/tests/manual/dc_motor/motor_test.py`와 같은 `BOARD` 핀 번호 기반 MDD10A 제어
- 서보 모터: `jetson/tests/manual/servo/servo_test.py`와 같은 PCA9685 기반 제어

`tegra` 핀 이름을 쓰지 않고도 함께 동작하도록 만든 통합 테스트 스크립트다.

## Default Wiring

- Jetson `BOARD 32` -> MDD10A `PWM1`
- Jetson `BOARD 31` -> MDD10A `DIR1`
- Jetson `BOARD 33` -> MDD10A `PWM2`
- Jetson `BOARD 29` -> MDD10A `DIR2`
- Jetson `GND` -> MDD10A `GND`
- Jetson I2C -> PCA9685
- PCA9685 `channel 0` -> servo signal

## Usage

기본 실행:

```bash
sudo .venv/bin/python jetson/tests/manual/motor_servo/combined_test.py
```

기본값은 아래 동작을 수행한다.

- DC 모터 channel1, channel2를 `10% -> 50% -> 100%` 듀티로 정/역방향 시험
- 서보 channel0을 `90 -> 180 -> 0` 각도로 2초 간격 반복

예시:

```bash
sudo .venv/bin/python jetson/tests/manual/motor_servo/combined_test.py \
  --disable-channel2 \
  --duties 20,40 \
  --servo-channel 1 \
  --servo-angles 90,135,45
```
