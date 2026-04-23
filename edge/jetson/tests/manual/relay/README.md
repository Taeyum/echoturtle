# relay

Jetson GPIO로 릴레이 모듈 1채널을 수동 시험하는 디렉터리다.

사용자는 `BOARD` 핀 번호 기준으로만 설정하면 되고, 드라이버는 `active_low` 옵션으로 LOW/HIGH active 구성을 바꿀 수 있다.

## Default Wiring

- Jetson `BOARD 7` -> Relay `IN`
- Jetson `BOARD 2` -> Relay `VCC`
- Jetson `BOARD 6` -> Relay `GND`

## Pin Setup

Jetson-IO에서 아래처럼 설정되어 있어야 한다.

- `Pin 7` -> `GPIO`

설정 후 재부팅:

```bash
sudo /opt/nvidia/jetson-io/jetson-io.py
```

## Usage

기본 실행:

```bash
sudo .venv/bin/python jetson/tests/manual/relay/relay_test.py
```

기본 테스트는 `3초 ON -> 3초 OFF`를 3회 반복한다.
