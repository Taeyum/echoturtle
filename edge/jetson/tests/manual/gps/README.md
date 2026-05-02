# GPS 수동 테스트

GPS 상태를 아주 가볍게 확인하는 수동 테스트 디렉터리다.

현재 단계의 목표는 `ROS` 없이 콘솔에서 아래 값이 보이는지 확인하는 것이다. Jetson에서
`GY-NEO6MV2` UART 수신이 불안정했던 이력이 있으므로, 재시도 순서는 `gpsd`보다 raw
UART NMEA 확인을 먼저 둔다.

실시간 관측은 이 디렉터리의 콘솔 스크립트로 수행한다. 이 디렉터리의 스크립트들은 모두
단독 실행을 전제로 한 현장 진단 도구이며, 자동 테스트나 상시 런타임 경로에는 포함하지 않는다.

- `lat`
- `lon`
- `fix`
- `sats`
- `speed_kph`

## 배선

배선 설명은 [wiring.md](/home/jetson/S14P31C205/edge/jetson/docs/hardware/wiring.md) 를 참고하고, 실제 코드에서 쓰는 고정 핀 값의 원본은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py) 를 기준으로 한다.

값을 바꿔야 하면 문서보다 `pins.py`를 먼저 수정한다.

현재 코드 기준 기본값:

- `gpsd`용 Linux UART 장치: `/dev/ttyTHS1`
- 통신 속도: `9600`
- Jetson GPS VCC: `Pin 4 (5V)`
- Jetson GPS GND: `Pin 6`
- Jetson TX: `Pin 8`
- Jetson RX: `Pin 10`
- Raspberry Pi 4B 성공 조건: GPS `VCC`를 `5V`, `GND`를 공통 접지, GPS `TX`를 Pi
  `pin 10/RXD0`, GPS `RX`를 Pi `pin 8/TXD0`에 연결하고 `/dev/serial0`에서
  `9600 baud` NMEA를 직접 읽음

현재 GPS 배선은 `Pin 4/6/8/10`으로 고정한다. 전원은 `5V`를 쓰지만 Jetson UART RX는
`3.3V` 로직 기준이므로 GPS `TX` 출력이 `3.3V`인지 먼저 확인하거나 레벨 시프터를 넣는다.

## 환경

```bash
source .venv/bin/activate
```

필요하면 시스템 패키지와 Python 의존성을 설치한다.

```bash
sudo apt update
sudo apt install -y gpsd gpsd-clients python3-pip python3-dev python3-venv
python -m pip install -r requirements.txt
```

raw UART 스크립트는 `pyserial`, `pynmea2`가 필요하다. `gps_console.py`는 `gpsd`를 읽는
프로젝트 드라이버를 사용한다.

## 독립 실행 스크립트 요약

| 스크립트 | 목적 | 기본 동작 |
| --- | --- | --- |
| `uart_loopback_scan.py` | Jetson `Pin 8/10`이 실제 어떤 UART 장치에 매핑되는지 확인 | GPS를 빼고 TX/RX를 점퍼로 연결한 뒤 `/dev/ttyTHS*`를 `9600 baud`로 스캔 |
| `jetson_uart_diagnostics.py` | UART 장치 노드, 그룹 권한, device-tree alias, 커널 메시지, pinmux 단서를 출력 | 일반 사용자로 실행 가능하며, debugfs pinmux 확인은 `sudo` 실행이 더 완전함 |
| `gps_nmea_uart_console.py` | `gpsd`를 우회해서 GPS raw NMEA를 직접 읽고 `GGA/RMC`를 해석 | 포트 미지정 시 `/dev/ttyTHS1`, `/dev/ttyTHS0`, `/dev/ttyS0`, `/dev/ttyUSB0`, `/dev/ttyACM0` 순서로 시도 |
| `uart_pattern_sender.py` | 반대편 장치나 로직 분석기로 UART 송신 경로를 확인 | `/dev/ttyTHS1 / 9600 baud`로 반복 패턴 송신 |
| `gps_console.py` | 실제 애플리케이션과 같은 `gpsd` 경로를 확인 | `127.0.0.1:2947`에 연결해서 `fix`, `lat`, `lon`, `sats_used` 등을 출력 |

## 중복 코드 메모

GPS 수동 테스트 스크립트에는 아래 코드가 일부 중복되어 있다.

- UART 포트 후보 목록
- `serial.Serial(...)` 열기와 `rts/dtr=False` 설정
- raw byte를 hex로 출력하는 `format_bytes(...)`
- 콘솔용 argparse 구성

현재는 각 파일이 현장에서 복사하거나 단독 실행하기 쉬워야 하므로 중복을 허용한다. 기능이 더
늘어나거나 같은 수정이 반복되면 `jetson/tests/manual/gps/_uart_utils.py` 같은 작은 공통
헬퍼로 분리한다.

## 1차 실행: raw UART NMEA 확인

GPS 모듈을 연결하기 전에 Jetson UART 포트와 핀 매핑부터 확인한다. GPS를 빼고 Jetson
`Pin 8 (UART TX)`와 `Pin 10 (UART RX)`를 점퍼로 직접 연결한 뒤 자동 스캔을 실행한다.

```bash
python jetson/tests/manual/gps/uart_loopback_scan.py
```

특정 포트만 확인할 때:

```bash
python jetson/tests/manual/gps/uart_loopback_scan.py -p /dev/ttyTHS1 /dev/ttyTHS2 /dev/ttyS0
```

`PASS`가 나온 포트가 실제 pin 8/10 loopback에 연결된 UART 후보이다. 이 포트가 확인된 뒤에
GPS raw NMEA 확인으로 넘어간다.

loopback이 모든 `/dev/ttyTHS*` 포트에서 실패하면 Jetson-IO 적용 상태, device-tree UART
alias, serial console 점유 여부를 진단한다.

```bash
python jetson/tests/manual/gps/jetson_uart_diagnostics.py
sudo python jetson/tests/manual/gps/jetson_uart_diagnostics.py
```

`gpsd`가 UART를 잡고 있으면 raw 테스트와 충돌할 수 있으므로 먼저 멈춘다.

```bash
sudo systemctl stop gpsd
```

Pi에서 성공한 테스트와 같은 방식으로 UART에서 NMEA 문장을 직접 읽는다.

```bash
python jetson/tests/manual/gps/gps_nmea_uart_console.py -p /dev/ttyTHS1 --raw
```

포트를 모르면 `-p`를 빼고 기본 후보를 순서대로 시도하게 할 수 있다.

```bash
python jetson/tests/manual/gps/gps_nmea_uart_console.py --raw
```

줄 단위 수신이 안 되면 byte chunk 모드나 baudrate 스캔을 사용한다.

```bash
python jetson/tests/manual/gps/gps_nmea_uart_console.py -p /dev/ttyTHS1 --chunks --hex
python jetson/tests/manual/gps/gps_nmea_uart_console.py -p /dev/ttyTHS1 --scan-baud
```

성공 기준:

- `RAW: $GNGGA...`, `RAW: $GPGGA...`, `RAW: $GNRMC...`, 또는 `RAW: $GPRMC...` 같은 줄이 보임
- fix 전에는 `GGA: no fix yet`, `RMC: navigation data invalid/no fix yet` 이 나올 수 있음
- 깨진 문자나 checksum 오류가 반복되면 baudrate, 포트, 전원, 공통 GND, 로직 레벨을 다시 확인

Jetson에서 raw NMEA가 정상으로 보인 뒤에만 `gpsd` 설정으로 넘어간다.

## 2차 실행: gpsd 확인

`gpsd`가 Jetson UART 장치를 바로 보도록 `/etc/default/gpsd`를 아래처럼 맞춘다.

```bash
DEVICES="/dev/ttyTHS1"
GPSD_OPTIONS="-n"
USBAUTO="true"
```

적용:

```bash
sudo systemctl restart gpsd
```

자세한 설정 절차는 [gpsd_setup.md](/home/jetson/S14P31C205/edge/jetson/docs/hardware/gpsd_setup.md) 를 참고한다.

## gpsd 콘솔 실행

```bash
python jetson/tests/manual/gps/gps_console.py
```

기본값은 `127.0.0.1:2947` 이고, 필요하면 `gpsd` 주소를 바꿔 실행한다.

```bash
python jetson/tests/manual/gps/gps_console.py --host 192.168.0.10 --port 2947
```

실시간 수신 확인은 먼저 `gpsd` 쪽에서 장치가 잡히는지 보는 편이 빠르다.

```bash
gpspipe -w
```

장치가 정상 등록되면 최소한 아래와 비슷하게 보인다.

```json
{"class":"DEVICES","devices":[{"class":"DEVICE","path":"/dev/ttyTHS1","bps":9600}]}
```

## 성공 기준

- `connected to gpsd host=... port=...`
- 실내 또는 초기 수신 전에는 `waiting for gpsd data...` 가 출력될 수 있음
- 이후 줄마다 `fix`, `lat`, `lon`, `sats_used` 등이 출력
- 실외 또는 창가에서 시간이 지나면 `fix=2d` 또는 `fix=3d` 로 바뀌고 좌표가 실제 위치 근처로 변함
- 실내에서는 `fix=no-fix` 상태가 계속될 수 있음
- `Ctrl+C` 전까지 계속 출력
