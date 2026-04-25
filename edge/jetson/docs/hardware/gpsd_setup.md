# gpsd setup

Jetson GPS는 `gpsd`를 통해 읽는 구성을 기본값으로 사용한다. 이 문서는 Jetson UART GPS를 `gpsd`에 등록하고 확인하는 절차를 정리한다.

## 대상 장치

- GPS module: GY-NEO6MV2
- Linux device: `/dev/ttyTHS1`
- Baud rate: `9600`
- Jetson TX: `Pin 8`
- Jetson RX: `Pin 10`

## 패키지 설치

```bash
sudo apt update
sudo apt install -y gpsd gpsd-clients nano
```

## gpsd 설정

설정 파일:

```bash
sudo nano /etc/default/gpsd
```

아래처럼 맞춘다.

```bash
DEVICES="/dev/ttyTHS1"
GPSD_OPTIONS="-n"
USBAUTO="true"
```

의미:

- `DEVICES="/dev/ttyTHS1"`: Jetson UART GPS 장치를 `gpsd`에 명시적으로 등록
- `GPSD_OPTIONS="-n"`: 클라이언트가 붙기 전에도 장치를 바로 읽도록 설정
- `USBAUTO="true"`: USB GPS를 추가로 쓰는 경우 hotplug 자동 등록 유지

## 적용

```bash
sudo systemctl restart gpsd
```

## 확인

```bash
gpspipe -w
```

정상 등록되면 최소한 아래와 비슷한 출력이 보여야 한다.

```json
{"class":"DEVICES","devices":[{"class":"DEVICE","path":"/dev/ttyTHS1","bps":9600}]}
```

이 단계는 `gpsd`가 장치를 읽고 있다는 뜻이다. 아직 `TPV` 또는 `SKY`가 안 보여도 장치 등록 자체는 성공일 수 있다.

## 콘솔 확인

```bash
source .venv/bin/activate
python jetson/tests/manual/gps/gps_console.py
```

예상 출력:

```text
connected to gpsd host=127.0.0.1 port=2947
waiting for gpsd data...
```

위성 신호가 들어오면 아래처럼 바뀐다.

```text
[12:34:56] fix=no-fix lat=- lon=- sats_used=0
[12:35:10] fix=2d lat=37.123456 lon=127.123456 sats_used=4
```

## 해석

- `devices=[]`: `gpsd`에 GPS 장치가 등록되지 않음
- `waiting for gpsd data...`: `gpsd`는 살아 있지만 아직 `TPV` 보고가 없음
- `fix=no-fix`: 장치는 읽히지만 위성 고정 실패
- `fix=2d` 또는 `fix=3d`: 위치 고정 성공

실내, 보안 구역, 금속 구조물 주변에서는 `fix=no-fix` 상태가 오래 유지될 수 있다.
