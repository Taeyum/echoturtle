# gps

`gpsd`에 연결해서 GPS 상태를 아주 가볍게 확인하는 수동 테스트 디렉터리다.

현재 단계의 목표는 `ROS` 없이 콘솔에서 아래 값이 보이는지 확인하는 것이다.

실시간 관측 자체는 운영용 콘솔 앱을 사용하지만, 이 문서는 그 앱으로 수행하는 수동 검증 절차를 설명한다.

- `lat`
- `lon`
- `fix`
- `sats`
- `speed_kph`

## Wiring

배선 설명은 [wiring.md](/home/jetson/S14P31C205/edge/jetson/docs/hardware/wiring.md) 를 참고하고, 실제 코드에서 쓰는 고정 핀 값의 원본은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py) 를 기준으로 한다.

값을 바꿔야 하면 문서보다 `pins.py`를 먼저 수정한다.

현재 배선 기본값:

- Linux UART device for `gpsd`: `/dev/ttyTHS1`
- Baud rate: `9600`
- Jetson TX: `Pin 8`
- Jetson RX: `Pin 10`

## Environment

```bash
source .venv/bin/activate
```

필요하면 시스템 패키지를 설치한다.

```bash
sudo apt update
sudo apt install -y gpsd gpsd-clients python3-pip python3-dev python3-venv
```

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

## Run

```bash
python jetson/apps/gps_console.py
```

기본값은 `127.0.0.1:2947` 이고, 필요하면 `gpsd` 주소를 바꿔 실행한다.

```bash
python jetson/apps/gps_console.py --host 192.168.0.10 --port 2947
```

실시간 수신 확인은 먼저 `gpsd` 쪽에서 장치가 잡히는지 보는 편이 빠르다.

```bash
gpspipe -w
```

장치가 정상 등록되면 최소한 아래와 비슷하게 보인다.

```json
{"class":"DEVICE","path":"/dev/ttyTHS1","bps":9600}
```

## Success Criteria

- `connected to gpsd host=... port=...`
- 실내 또는 초기 수신 전에는 `waiting for gpsd data...` 가 출력될 수 있음
- 이후 줄마다 `fix`, `lat`, `lon`, `sats_used` 등이 출력
- 실외 또는 창가에서 시간이 지나면 `fix=2d` 또는 `fix=3d` 로 바뀌고 좌표가 실제 위치 근처로 변함
- 실내에서는 `fix=no-fix` 상태가 계속될 수 있음
- `Ctrl+C` 전까지 계속 출력
