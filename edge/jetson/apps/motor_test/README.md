# motor_test

Jetson GPIO로 Cytron MDD10A의 2개 채널 `PWM1/DIR1`, `PWM2/DIR2`를 직접 제어해 DC 모터를 시험하는 앱 디렉터리다.

## Files

- `motor_test.py`: MDD10A 2채널 테스트 스크립트
- `RUN.md`: 권장 배선과 실행 예시

## Default Wiring

- Jetson `BOARD 32` -> MDD10A `PWM1`
- Jetson `BOARD 31` -> MDD10A `DIR1`
- Jetson `BOARD 33` -> MDD10A `PWM2`
- Jetson `BOARD 29` -> MDD10A `DIR2`
- Jetson `GND` -> MDD10A `GND`

## Usage

두 채널 모두 테스트:

```bash
python3 jetson/apps/motor_test/motor_test.py
```

기본값은 `--duties 10,15,20 --reverse-too`와 같다.

채널 1만 테스트:

```bash
python3 jetson/apps/motor_test/motor_test.py --disable-channel2
```

정방향만 테스트:

```bash
python3 jetson/apps/motor_test/motor_test.py --forward-only
```
