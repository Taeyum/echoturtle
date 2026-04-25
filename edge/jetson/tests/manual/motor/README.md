# motor

Jetson GPIO로 Cytron MDD10A의 2개 채널 `PWM1/DIR1`, `PWM2/DIR2`를 직접 제어해 DC 모터를 수동 시험하는 디렉터리다.

사용자는 계속 `BOARD` 핀 번호를 기준으로 설정하면 되고, GPIO 모드와 pin setup/cleanup 정책은 공통 드라이버 레이어에서만 관리한다.

## Default Wiring

- Jetson `BOARD 32` -> MDD10A `PWM1`
- Jetson `BOARD 31` -> MDD10A `DIR1`
- Jetson `BOARD 33` -> MDD10A `PWM2`
- Jetson `BOARD 29` -> MDD10A `DIR2`
- Jetson `GND` -> MDD10A `GND`

MDD10A 수동 테스트 버튼 기준은 `M1A = left forward`, `M1B = left reverse`, `M2A = right forward`, `M2B = right reverse`로 맞춘다.
코드에서 forward에 해당하는 DIR polarity는 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py)의 `left_forward_high`, `right_forward_high`를 기본값으로 사용한다.

## Pin Setup

Jetson-IO에서 아래처럼 설정되어 있어야 한다.

- `Pin 32` -> `pwm7`
- `Pin 31` -> `GPIO`
- `Pin 33` -> `pwm5`
- `Pin 29` -> `GPIO`

설정 후 재부팅:

```bash
sudo /opt/nvidia/jetson-io/jetson-io.py
```

## Usage

두 채널 모두 테스트:

```bash
sudo .venv/bin/python jetson/tests/manual/motor/motor_test.py
```

기본값은 `--duties 20,30`과 같다.

기본 테스트는 양쪽 모터를 동시에 움직여 `20%`, `30%` 듀티별로 전진, 후진, 제자리 좌회전, 제자리 우회전을 확인하는 짧은 smoke test다.
최대 출력이나 부하 테스트가 필요할 때만 `--duties 20,40,60`처럼 값을 늘려서 실행한다.

채널 1만 단독 테스트:

```bash
sudo .venv/bin/python jetson/tests/manual/motor/motor_test.py --disable-channel2
```

정방향만 테스트:

```bash
sudo .venv/bin/python jetson/tests/manual/motor/motor_test.py --forward-only
```
