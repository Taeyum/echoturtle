# servo_test

Jetson에서 직접 서보를 테스트하기 위한 간단한 앱 디렉터리다.

## Files

- `servo_test.py`: Adafruit 라이브러리 기반 예제
- `servo_test_smbus2.py`: `smbus2`로 PCA9685 레지스터를 직접 제어하는 저수준 예제
- `servo_test_channel0_minimal.py`: 채널 0만 대상으로 펄스만 보내는 최소 테스트
- `RUN.md`: Jetson에서 실제로 실행하는 순서를 정리한 문서

## Hardware

- Servo: MG996 series
- Driver: PCA9685
- Default frequency: `50Hz`
- Recommended bus from current probe result: `i2c-7`

## Setup

필요 라이브러리:

```bash
pip install -r requirements.txt
```

I2C가 켜져 있어야 하고, PCA9685 기본 주소는 `0x40`이다.

외부 전원으로 서보를 공급하고, Jetson은 `GND`와 `PWM signal`만 공유하는 구성을 권장한다.

## Usage - Adafruit libraries

```bash
python3 edge/jetson/apps/servo_test/servo_test.py --bus 7 --address 0x40 --channel 0
```

## Usage - smbus2 low-level

```bash
python3 edge/jetson/apps/servo_test/servo_test_smbus2.py --bus 7 --address 0x40 --channel 0
```

## Notes

- 두 스크립트 모두 기본 버스가 `7`, 기본 채널은 `all`로 설정되어 있다.
- MG996는 기구적으로 끝단 충격이 커서, 기본 각도 범위는 `70`~`110`도로 보수적으로 잡아두었다.
- 버스를 바꾸려면 `--bus 1`처럼 인자만 바꾸면 된다.
- 라이브러리가 없으면 실행 시 `ImportError`가 발생하며, 그 경우 `pip install -r requirements.txt`를 먼저 실행하면 된다.
