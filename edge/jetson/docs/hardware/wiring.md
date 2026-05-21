# Jetson 배선 가이드

Jetson 기반 제어 시스템의 기본 배선과 사전 설정을 정리한 문서다.

실제 코드에서 사용하는 고정 핀/채널 값의 원본은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py) 이다.

## Jetson-IO 설정

실제로 사용하는 핀 기능이 먼저 맞아야 한다.

Jetson-IO는 핀 하나씩이 아니라 기능 그룹 단위로 바뀌는 경우가 있어서, 아래 목록에는
"실사용 핀"과 "같은 그룹에 포함되어 함께 바뀌는 핀"이 같이 보일 수 있다.

즉, 아래 항목은 "이 프로젝트에서 직접 쓰는 핀만 전부 연결해야 한다"는 뜻이 아니라,
"Jetson-IO 설정 결과로 이런 핀 상태를 기대한다"는 의미다.

### 필수 핀

현재 프로젝트에서 실제로 사용하는 핀은 아래와 같다.

- `Pin 16 (GPIO)` -> `gpio`
- `Pin 18 (GPIO)` -> `gpio`
- `Pin 19 (GPIO)` -> `gpio`
- `Pin 21 (GPIO)` -> `gpio`
- `Pin 29 (GPIO)` -> `GPIO`
- `Pin 31 (GPIO)` -> `GPIO`
- `Pin 32 (PWM)` -> `pwm7`
- `Pin 33 (PWM)` -> `pwm5`
- `Pin 17 (3.3V)` -> IMU 전원
- `Pin 27 (I2C2 SDA)` -> IMU SDA
- `Pin 28 (I2C2 SCL)` -> IMU SCL
- `Pin 30 (GND)` -> IMU GND
- `Pin 8 (UART TX)` -> GPS RX
- `Pin 10 (UART RX)` -> GPS TX
- `Pin 7 (GPIO)` -> Relay IN

### 그룹 단위 설정 영향

아래 핀들은 현재 코드에서 직접 쓰지 않더라도, Jetson-IO 기능 그룹을 `gpio`로 바꾸는 과정에서
함께 같은 상태가 될 수 있다.

- `Pin 13 (GPIO)` -> `gpio`
- `Pin 22 (GPIO)` -> `gpio`
- `Pin 23 (GPIO)` -> `gpio`
- `Pin 24 (GPIO)` -> `gpio`
- `Pin 26 (GPIO)` -> `gpio`
- `Pin 37 (GPIO)` -> `gpio`

설정 명령:

```bash
sudo /opt/nvidia/jetson-io/jetson-io.py
```

## PCA9685 서보 배선

Jetson과 PCA9685는 I2C로 연결한다.

| Jetson | PCA9685 | 비고 |
| --- | --- | --- |
| `Pin 1 (3.3V)` | `VCC` | PCA9685 로직 전원 |
| `Pin 3 (SDA)` | `SDA` | I2C 데이터 |
| `Pin 5 (SCL)` | `SCL` | I2C 클록 |
| `Pin 6 (GND)` | `GND` | 공통 GND |

서보 전원은 외부 전원을 사용한다.

| 외부 전원 | PCA9685 | 비고 |
| --- | --- | --- |
| `5V` | `V+` | 서보 전원 |
| `GND` | `GND` | Jetson GND와 공통 접지 필요 |

## MDD10A DC 모터 배선

Jetson은 MDD10A의 PWM/DIR 입력을 직접 제어한다.

| Jetson | MDD10A | 비고 |
| --- | --- | --- |
| `Pin 31 (GPIO)` | `DIR1` | 왼쪽 모터 방향 |
| `Pin 32 (PWM)` | `PWM1` | 왼쪽 모터 속도 |
| `Pin 29 (GPIO)` | `DIR2` | 오른쪽 모터 방향 |
| `Pin 33 (PWM)` | `PWM2` | 오른쪽 모터 속도 |
| `Pin 34 (GND)` | `GND` | 공통 접지 |

MDD10A 보드의 수동 테스트 버튼 기준은 아래처럼 맞춘다.

| MDD10A 버튼 | 기대 휠 동작 |
| --- | --- |
| `M1A` | 왼쪽 휠 전진 |
| `M1B` | 왼쪽 휠 후진 |
| `M2A` | 오른쪽 휠 전진 |
| `M2B` | 오른쪽 휠 후진 |

이 프로젝트의 코드 기준은 `PWM1/DIR1 = left motor`, `PWM2/DIR2 = right motor`다.
현재 하드웨어 방향 설정은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py)의 `left_forward_high`, `right_forward_high` 값을 따른다.
MDD10A 버튼 기준으로 `A = forward`, `B = reverse`가 되도록 배선을 맞춘 뒤, 코드의 forward 명령이 반대로 움직이면 이 값을 수정한다.

## 엔코더 배선

엔코더 입력은 GPIO 4개를 사용한다.

| Jetson | 엔코더 신호 | 비고 |
| --- | --- | --- |
| `Pin 16 (GPIO)` | `Left Encoder A` | 왼쪽 휠 엔코더 A 채널 |
| `Pin 18 (GPIO)` | `Left Encoder B` | 왼쪽 휠 엔코더 B 채널 |
| `Pin 19 (GPIO)` | `Right Encoder A` | 오른쪽 휠 엔코더 A 채널 |
| `Pin 21 (GPIO)` | `Right Encoder B` | 오른쪽 휠 엔코더 B 채널 |

엔코더 방향 보정은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py)의 `left_invert_direction`, `right_invert_direction` 값을 따른다.
현재 기준은 forward 주행 시 left/right encoder count가 모두 양수로 증가하도록 `right_invert_direction=True`로 둔다.

엔코더 count 확인용 콘솔은 [encoder_console.py](/home/jetson/S14P31C205/edge/jetson/tests/manual/encoder/encoder_console.py) 를 사용한다.

## IMU 배선

IMU는 `BNO085` 기준이며, Jetson 헤더에서는 `i2c2` 핀을 사용하고 Linux에서는 기본적으로 `i2c-1 / 0x4B`로 접근한다.

| Jetson | IMU | 비고 |
| --- | --- | --- |
| `Pin 17 (3.3V)` | `VCC` | 3.3V 로직/전원 |
| `Pin 27 (I2C2 SDA)` | `SDA` | I2C 데이터 |
| `Pin 28 (I2C2 SCL)` | `SCL` | I2C 클록 |
| `Pin 30 (GND)` | `GND` | 공통 접지 |

IMU 콘솔은 [imu_console.py](/home/jetson/S14P31C205/edge/jetson/tests/manual/imu/imu_console.py) 를 사용한다.

## GPS 배선

GPS는 `GY-NEO6MV2` 기준이며, Jetson 헤더에서는 `UART` 핀을 사용한다. 실제 애플리케이션은
`gpsd`를 통해 `/dev/ttyTHS1 / 9600 baud` 장치를 읽는 구성을 기준으로 한다. 다만
Jetson에서 수신 문제가 있었고 같은 모듈이 Raspberry Pi 4B에서는 `5V` 전원과
`/dev/serial0 / 9600 baud` raw NMEA 테스트로 정상 동작했으므로, 재검증은 raw UART
수신 확인을 먼저 수행한다.

코드 기준 기본 GPS 전원 핀은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py)의
`power_pin=4`, 즉 `Pin 4 (5V)`이다. 현재 GPS 배선은 `Pin 4/6/8/10`으로 고정한다.

| Jetson | GPS | 비고 |
| --- | --- | --- |
| `Pin 4 (5V)` | `VCC` | 코드와 문서의 기본값 |
| `Pin 6 (GND)` | `GND` | 공통 접지 |
| `Pin 8 (UART TX)` | `RX` | Jetson TX -> GPS RX |
| `Pin 10 (UART RX)` | `TX` | Jetson RX <- GPS TX |

Raw UART 확인은 [gps_nmea_uart_console.py](/home/jetson/S14P31C205/edge/jetson/tests/manual/gps/gps_nmea_uart_console.py) 를 먼저 사용한다.
Jetson UART 포트 매핑 확인은 [uart_loopback_scan.py](/home/jetson/S14P31C205/edge/jetson/tests/manual/gps/uart_loopback_scan.py) 를 사용한다.
`gpsd` 확인은 [gps_console.py](/home/jetson/S14P31C205/edge/jetson/tests/manual/gps/gps_console.py) 를 사용한다.

`gpsd` 설정과 운영 절차는 [gpsd_setup.md](/home/jetson/S14P31C205/edge/jetson/docs/hardware/gpsd_setup.md) 를 참고한다.

## 릴레이 배선

단일 릴레이는 GPIO 1개를 사용한다.

| Jetson | 릴레이 | 비고 |
| --- | --- | --- |
| `Pin 7 (GPIO)` | `IN` | 릴레이 제어 입력 |
| `Pin 2 (5V)` | `VCC` | 릴레이 모듈 전원 |
| `Pin 6 (GND)` | `GND` | 공통 접지 |

기본 구성은 `active_low=True` 이므로 `GPIO LOW`가 relay ON 이다.

## 배선 체크리스트

- Jetson, PCA9685, MDD10A의 GND가 서로 공통인지 확인
- Encoder와 IMU도 Jetson과 공통 GND인지 확인
- GPS와도 Jetson 공통 GND인지 확인
- 서보 전원은 Jetson 5V가 아니라 외부 전원을 사용
- IMU가 3.3V 동작 장치인지 확인
- GPS UART 전압 레벨이 Jetson RX 허용 범위인 `3.3V`인지 확인
- Jetson-IO 설정 후 재부팅했는지 확인
- Jetson-IO에서 함께 바뀐 그룹 핀은 "참고 상태"로 보고, 실제 배선은 사용 핀 기준으로 확인
- PWM 핀과 GPIO 핀이 뒤바뀌지 않았는지 확인

## 런타임 권한 참고

- 기본 실행은 일반 사용자 권한(`.venv/bin/python ...`)을 권장한다.
- UART/serial 장치 접근이 필요한 경우 사용자 계정을 `dialout` 그룹에 추가한다.
  - 예: `sudo usermod -aG dialout jetson`
  - 그룹 변경 후에는 재로그인(또는 재부팅)해야 반영된다.
- GPIO 접근이 계속 실패하면 해당 장치 노드 권한(예: `/dev/gpiochip*`)과 udev 규칙을 점검한다.
- `sudo` 실행은 임시 우회로만 사용하고, 장기 운영은 사용자 권한 설정으로 맞춘다.
