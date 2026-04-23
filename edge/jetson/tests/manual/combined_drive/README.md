# combined_drive

`drive` 계층의 추상화를 사용해 DC 모터와 서보 모터를 함께 수동 시험하는 디렉터리다.

## 구성

- DC 모터: `DCMotorDriveController`
- 서보 모터: `ServoDriveController`
- 통합 제어: `CombinedDriveController`

## Usage

기본 실행:

```bash
sudo .venv/bin/python jetson/tests/manual/combined_drive/combined_drive_test.py
```

예시:

```bash
sudo .venv/bin/python jetson/tests/manual/combined_drive/combined_drive_test.py \
  --disable-channel2 \
  --duties 20,40 \
  --servo-channel 1 \
  --servo-angles 90,135,45
```

기본 동작은 아래와 같다.

- DC 모터 channel1, channel2를 `10% -> 50% -> 100%` 듀티로 정/역방향 시험
- 서보 channel0을 `90 -> 180 -> 0` 각도로 2초 간격 반복
