# encoder

모터 엔코더의 A/B 채널 펄스를 Jetson GPIO로 직접 읽어 count를 확인하는 수동 테스트 디렉터리다.

현재 단계의 목표는 `ROS` 없이 콘솔에서 좌/우 엔코더 count가 실제로 변하는지 확인하는 것이다.

실시간 관측은 이 디렉터리의 콘솔 스크립트로 수행한다.

## Wiring

배선 설명은 [wiring.md](/home/jetson/S14P31C205/edge/jetson/docs/hardware/wiring.md) 를 참고하고, 실제 코드에서 쓰는 고정 핀 값의 원본은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py) 를 기준으로 한다.

값을 바꿔야 하면 문서보다 `pins.py`를 먼저 수정한다.

현재 기본값:

- left encoder A: `Pin 16`
- left encoder B: `Pin 18`
- right encoder A: `Pin 19`
- right encoder B: `Pin 21`

방향 보정값은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py)의 `left_invert_direction`, `right_invert_direction`를 따른다.
현재 기본값은 forward 주행 시 좌/우 count가 같은 부호가 되도록 right encoder를 invert한다.

## Run

Raw console:

```bash
source .venv/bin/activate
python jetson/tests/manual/encoder/encoder_console.py
```

Calibration:

```bash
sudo .venv/bin/python jetson/tests/manual/encoder/encoder_calibration.py
```

## Expected Output

- 시작 시 좌/우 핀 매핑 출력
- 이후 한 줄이 빠르게 갱신되면서 좌/우 `count`, `delta`, `cps`, raw `state`, `invalid` 출력
- 바퀴나 엔코더를 움직이면 해당 count가 실제로 변함

## Debug

손으로 바퀴를 돌리는데 count가 `0`에 머물면 먼저 raw `state` 값을 확인한다.
`state`는 A/B 입력을 2비트로 표시한 값이며, 정상이라면 천천히 돌릴 때 `00`, `01`, `11`, `10` 계열로 변한다.

edge callback이 의심되면 polling 진단을 켠다.

```bash
python jetson/tests/manual/encoder/encoder_console.py --poll --interval 0.01
```

- `state`도 안 바뀌면 배선, 전원, GND 공통, 엔코더 출력 전압/풀업 문제를 먼저 의심한다.
- `state`는 바뀌는데 `count`가 안 오르면 A/B 전이 순서, 노이즈, invalid transition을 확인한다.

## Calibration

`encoder_calibration.py`는 차체를 공중에 띄운 상태에서 모터로 바퀴를 천천히 자동 회전시키고, 사람이 눈으로 한 바퀴를 확인한 순간 `Ctrl-C`를 눌러 엔코더 counts-per-revolution을 측정한다.

기본 동작:

- left wheel 먼저 측정
- right wheel 다음 측정
- duty `8%`
- forward 방향
- 사용자가 각 바퀴를 눈으로 보고 정확히 `1`바퀴가 돌았을 때 `Ctrl-C`

더 천천히:

```bash
sudo .venv/bin/python jetson/tests/manual/encoder/encoder_calibration.py --duty 6
```

여러 바퀴로 평균 내기:

```bash
sudo .venv/bin/python jetson/tests/manual/encoder/encoder_calibration.py --turns 3
```

이 경우 눈으로 `3`바퀴를 확인한 순간 `Ctrl-C`를 누른다.

## Notes

- 현재 구현은 Jetson user-space GPIO edge detection 기반의 raw count 확인용이다.
- 콘솔 갱신 주기는 기본적으로 약 `50 ms`다.
- 속도 계산, 거리 환산, ROS publish는 아직 포함하지 않는다.
