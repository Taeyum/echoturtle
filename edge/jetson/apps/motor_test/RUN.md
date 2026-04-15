# MDD10A Motor Test Run Guide

Jetson의 PWM 핀과 GPIO 핀으로 MDD10A의 두 채널을 시험하는 실행 가이드다.

## 배선

- Jetson `Pin 32` -> MDD10A `PWM1`
- Jetson `Pin 31` -> MDD10A `DIR1`
- Jetson `Pin 33` -> MDD10A `PWM2`
- Jetson `Pin 29` -> MDD10A `DIR2`
- Jetson `GND` -> MDD10A `GND`

## 핀 기능 설정

Jetson-IO에서 최소한 아래처럼 설정되어 있어야 한다.

- `Pin 32` -> `pwm7`
- `Pin 31` -> `GPIO`
- `Pin 33` -> `pwm5`
- `Pin 29` -> `GPIO`

설정은 보통 아래처럼 한다.

```bash
sudo /opt/nvidia/jetson-io/jetson-io.py
```

저장 후 재부팅한다.

## 실행

프로젝트 루트에서:

```bash
cd /home/jetson/S14P31C205/edge
sudo python3 jetson/apps/motor_test/motor_test.py
```

기본 동작:

- 채널 1을 `10 -> 15 -> 20%` 듀티로 테스트
- 이어서 역방향도 테스트
- 다음으로 채널 2를 같은 패턴으로 테스트

지금 기본 실행은 아래 명령과 같다.

```bash
sudo python3 jetson/apps/motor_test/motor_test.py --duties 10,15,20 --reverse-too
```

채널 1만 보려면:

```bash
sudo python3 jetson/apps/motor_test/motor_test.py --disable-channel2
```

정방향만 보려면:

```bash
sudo python3 jetson/apps/motor_test/motor_test.py --forward-only
```

방향이 반대면 채널별로 논리 기준을 바꿀 수 있다.

```bash
sudo python3 jetson/apps/motor_test/motor_test.py --forward1-value low --forward2-value low
```
