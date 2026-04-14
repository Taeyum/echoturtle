# PCA9685 Servo Test Run Guide

Jetson에서 `i2c-7`, 주소 `0x40`의 PCA9685를 사용해 MG996 서보들을 여러 채널 또는 전체 채널로 안전하게 시험하는 실행 가이드다.

## 전제

- Jetson과 PCA9685 사이 I2C 통신은 이미 확인됨
- 현재 확인된 사용 버스는 `i2c-7`
- PCA9685 주소는 기본값 `0x40`
- 서보 전원은 외부 전원 사용
- Jetson은 I2C 신호만 전달

## 배선

- Jetson Pin 1 -> PCA9685 VCC
- Jetson Pin 3 -> PCA9685 SDA
- Jetson Pin 5 -> PCA9685 SCL
- Jetson Pin 6 -> PCA9685 GND
- 외부 서보 전원 `+` -> PCA9685 `V+`
- 외부 서보 전원 `-` -> PCA9685 `GND`
- Jetson GND와 외부 전원 GND는 공통이어야 함
- MG996 signal 선들 -> PCA9685 각 채널 signal 핀

## 1. 의존성 설치

프로젝트 루트에서 실행:

```bash
cd /home/jetson/S14P31C205/edge
python3 -m pip install -r requirements.txt
```

설치되는 핵심 패키지:

- `smbus2`
- `adafruit-blinka`
- `adafruit-extended-bus`
- `adafruit-circuitpython-pca9685`
- `adafruit-circuitpython-servokit`

## 2. I2C 장치 노드 확인

```bash
ls /dev/i2c-*
```

`/dev/i2c-7`가 보여야 한다.

## 3. 통신 재확인

`i2cdetect`에서 바로 안 보일 수 있으므로, 이미 확인하신 것처럼 `i2ctransfer` 기준으로 보는 편이 안전하다.

```bash
sudo i2ctransfer -y 7 w1@0x40 0x00 r1
```

정상 응답 예:

```text
0x7c
```

## 4. 가장 먼저 권장하는 실행 방법

먼저 저수준 버전으로 PCA9685 자체 제어가 되는지 확인하는 편이 좋다.

```bash
cd /home/jetson/S14P31C205/edge
python3 jetson/apps/servo_test/servo_test_smbus2.py --bus 7 --address 0x40 --channels all
```

이 스크립트는 다음 순서로 동작한다.

- PCA9685 초기화
- 50Hz 설정
- 선택한 모든 채널의 서보를 `90 -> 70 -> 110 -> 90` 범위에서 천천히 이동
- 종료 시 PWM 해제

기본 각도 범위는 MG996를 안전하게 보기 위해 보수적으로 잡혀 있다.

## 5. Adafruit 라이브러리 버전 실행

```bash
cd /home/jetson/S14P31C205/edge
python3 jetson/apps/servo_test/servo_test.py --bus 7 --address 0x40 --channels all
```

이 버전은 다음을 사용한다.

- `ExtendedI2C(7)`로 명시적 버스 선택
- `PCA9685` 라이브러리 초기화
- `ServoKit`으로 서보 각도 제어

## 6. 채널 선택 방법

전체 채널을 움직이려면:

```bash
python3 jetson/apps/servo_test/servo_test_smbus2.py --bus 7 --channels all
python3 jetson/apps/servo_test/servo_test.py --bus 7 --channels all
```

일부 채널만 움직이려면:

```bash
python3 jetson/apps/servo_test/servo_test_smbus2.py --bus 7 --channels 0,1,2,3
python3 jetson/apps/servo_test/servo_test.py --bus 7 --channels 0,1,2,3
```

## 7. 버스 번호 바꾸는 방법

예를 들어 나중에 버스가 바뀌면 `--bus`만 바꾸면 된다.

```bash
python3 jetson/apps/servo_test/servo_test_smbus2.py --bus 1
python3 jetson/apps/servo_test/servo_test.py --bus 1
```

주소를 바꾸려면 `--address 0x41`처럼 넘기면 된다.

## 8. 각도 범위를 더 좁게 시작하는 방법

처음에는 더 좁게 시작하는 것을 권장한다.

```bash
python3 jetson/apps/servo_test/servo_test_smbus2.py \
  --bus 7 \
  --address 0x40 \
  --channels all \
  --min-angle 80 \
  --max-angle 100 \
  --center-angle 90
```

또는 라이브러리 버전:

```bash
python3 jetson/apps/servo_test/servo_test.py \
  --bus 7 \
  --address 0x40 \
  --channels all \
  --min-angle 80 \
  --max-angle 100 \
  --center-angle 90
```

## 9. 속도를 더 천천히 하는 방법

```bash
python3 jetson/apps/servo_test/servo_test_smbus2.py \
  --bus 7 \
  --step-degrees 1 \
  --step-delay 0.08
```

- `--step-degrees`가 작을수록 부드럽게 움직임
- `--step-delay`가 클수록 더 천천히 움직임

## 10. 실행 중 기대 로그

정상 시작 시 예:

```text
Connected to PCA9685 on /dev/i2c-7, address=0x40, channels=[0, 1, 2, ...]
channel=0 angle=90
channel=1 angle=90
channel=2 angle=90
channel=0 angle=88
...
Servo test sequence completed.
```

## 11. 자주 만나는 문제

### `ImportError`

패키지가 없다는 뜻이다.

```bash
python3 -m pip install -r requirements.txt
```

### `I2C communication failed: [Errno 121] Remote I/O error`

가능성이 큰 원인:

- 버스 번호가 틀림
- PCA9685 전원 또는 GND 연결 문제
- SDA/SCL 반대 또는 접촉 불량
- 주소가 `0x40`이 아님

먼저 다시 확인:

```bash
sudo i2ctransfer -y 7 w1@0x40 0x00 r1
```

### 서보가 떨리기만 하고 안 움직임

가능성이 큰 원인:

- 외부 전원 용량 부족
- GND 공통 미구성
- 각도 범위가 서보/링키지에 비해 큼

이 경우엔 범위를 더 좁혀서 다시 시도:

```bash
python3 jetson/apps/servo_test/servo_test_smbus2.py --bus 7 --min-angle 85 --max-angle 95
```

## 12. 추천 시작 순서

1. `i2ctransfer`로 `i2c-7`, `0x40` 재확인
2. `servo_test_smbus2.py`로 가장 좁은 각도 범위 테스트
3. 정상 동작 확인 후 `servo_test.py` 라이브러리 버전 테스트

## 13. 실행 명령 요약

저수준 버전:

```bash
python3 /home/jetson/S14P31C205/edge/jetson/apps/servo_test/servo_test_smbus2.py --bus 7 --address 0x40 --channels all
```

라이브러리 버전:

```bash
python3 /home/jetson/S14P31C205/edge/jetson/apps/servo_test/servo_test.py --bus 7 --address 0x40 --channels all
```
