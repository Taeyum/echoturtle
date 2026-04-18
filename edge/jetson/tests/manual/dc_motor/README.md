# dc_motor

Jetson GPIO로 Cytron MDD10A의 2개 채널 `PWM1/DIR1`, `PWM2/DIR2`를 직접 제어해 DC 모터를 수동 시험하는 디렉터리다.

## Default Wiring

- Jetson `BOARD 32` -> MDD10A `PWM1`
- Jetson `BOARD 31` -> MDD10A `DIR1`
- Jetson `BOARD 33` -> MDD10A `PWM2`
- Jetson `BOARD 29` -> MDD10A `DIR2`
- Jetson `GND` -> MDD10A `GND`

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
sudo python3 jetson/tests/manual/dc_motor/motor_test.py
```

기본값은 `--duties 10,50,100 --reverse-too`와 같다.

채널 1만 테스트:

```bash
sudo python3 jetson/tests/manual/dc_motor/motor_test.py --disable-channel2
```

정방향만 테스트:

```bash
sudo python3 jetson/tests/manual/dc_motor/motor_test.py --forward-only
```

## TEGRA_SOC Variant

기존 `motor_test.py`는 `BOARD` 핀 번호 기반이다. 서보 코드와 같은 프로세스에서 함께 쓰기 위한 실험용 경로로
`motor_test_tegra.py`도 추가되어 있다.

이 스크립트는 물리 핀 번호 대신 Jetson.GPIO의 `TEGRA_SOC` 핀 이름을 직접 받는다.

```bash
sudo .venv/bin/python jetson/tests/manual/dc_motor/motor_test_tegra.py \
  --pwm1-pin <TEGRA_SOC_PWM1> \
  --dir1-pin <TEGRA_SOC_DIR1> \
  --pwm2-pin <TEGRA_SOC_PWM2> \
  --dir2-pin <TEGRA_SOC_DIR2>
```
