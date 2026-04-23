# encoder

모터 엔코더의 A/B 채널 펄스를 Jetson GPIO로 직접 읽어 count를 확인하는 수동 테스트 디렉터리다.

현재 단계의 목표는 `ROS` 없이 콘솔에서 좌/우 엔코더 count가 실제로 변하는지 확인하는 것이다.

실시간 관측 자체는 운영용 콘솔 앱을 사용하지만, 이 문서는 그 앱으로 수행하는 수동 검증 절차를 설명한다.

## Wiring

배선 설명은 [wiring.md](/home/jetson/S14P31C205/edge/jetson/docs/hardware/wiring.md) 를 참고하고, 실제 코드에서 쓰는 고정 핀 값의 원본은 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py) 를 기준으로 한다.

값을 바꿔야 하면 문서보다 `pins.py`를 먼저 수정한다.

현재 기본값:

- left encoder A: `Pin 16`
- left encoder B: `Pin 18`
- right encoder A: `Pin 19`
- right encoder B: `Pin 21`

## Run

```bash
source .venv/bin/activate
python jetson/apps/encoder_console.py
```

## Expected Output

- 시작 시 좌/우 핀 매핑 출력
- 이후 한 줄이 빠르게 갱신되면서 `left_count`, `left_delta`, `left_cps`, `right_count`, `right_delta`, `right_cps` 출력
- 바퀴나 엔코더를 움직이면 해당 count가 실제로 변함

## Notes

- 현재 구현은 Jetson user-space GPIO edge detection 기반의 raw count 확인용이다.
- 콘솔 갱신 주기는 기본적으로 약 `50 ms`다.
- 속도 계산, 거리 환산, ROS publish는 아직 포함하지 않는다.
