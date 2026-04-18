# Jetson Wiring Guide

Jetson 기반 제어 시스템의 기본 배선과 사전 설정을 정리한 문서다.

실제 코드에서 사용하는 고정 핀/채널 값의 원본은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py) 이다.

## Jetson-IO Setup

아래 핀 기능을 먼저 설정한 뒤 재부팅한다.

- `Pin 32 (PWM)` -> `pwm7`
- `Pin 31 (GPIO)` -> `GPIO`
- `Pin 33 (PWM)` -> `pwm5`
- `Pin 29 (GPIO)` -> `GPIO`

설정 명령:

```bash
sudo /opt/nvidia/jetson-io/jetson-io.py
```

## PCA9685 Servo Wiring

Jetson과 PCA9685는 I2C로 연결한다.

| Jetson | PCA9685 | Notes |
| --- | --- | --- |
| `Pin 1 (3.3V)` | `VCC` | PCA9685 로직 전원 |
| `Pin 3 (SDA)` | `SDA` | I2C data |
| `Pin 5 (SCL)` | `SCL` | I2C clock |
| `Pin 6 (GND)` | `GND` | 공통 GND |

서보 전원은 외부 전원을 사용한다.

| External Power | PCA9685 | Notes |
| --- | --- | --- |
| `5V` | `V+` | 서보 전원 |
| `GND` | `GND` | Jetson GND와 공통 접지 필요 |

## MDD10A DC Motor Wiring

Jetson은 MDD10A의 PWM/DIR 입력을 직접 제어한다.

| Jetson | MDD10A | Notes |
| --- | --- | --- |
| `Pin 31 (GPIO)` | `DIR1` | left motor direction |
| `Pin 32 (PWM)` | `PWM1` | left motor speed |
| `Pin 29 (GPIO)` | `DIR2` | right motor direction |
| `Pin 33 (PWM)` | `PWM2` | right motor speed |
| `Pin 34 (GND)` | `GND` | common ground |

## Wiring Checklist

- Jetson, PCA9685, MDD10A의 GND가 서로 공통인지 확인
- 서보 전원은 Jetson 5V가 아니라 외부 전원을 사용
- Jetson-IO 설정 후 재부팅했는지 확인
- PWM 핀과 GPIO 핀이 뒤바뀌지 않았는지 확인
