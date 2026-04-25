# combined_drive

`drive` 계층의 추상화를 사용해 DC 모터와 서보 모터를 같은 프로세스에서 동시에 제어할 수 있는지 확인하는 통합 테스트 디렉터리다.

목적은 주행 성능 검증이 아니라 `Jetson.GPIO` 기반 MDD10A DC 모터 제어와 `busio.I2C` 기반 PCA9685 서보 제어가 서로 충돌하지 않고 공존하는지 확인하는 것이다.

## 구성

- DC 모터: `DCMotorDriveController`
- 서보 모터: `ServoDriveController`
- 통합 제어: `CombinedDriveController`

## Usage

기본 실행:

```bash
sudo .venv/bin/python jetson/tests/integration/combined_drive/combined_drive_test.py
```

예시:

```bash
sudo .venv/bin/python jetson/tests/integration/combined_drive/combined_drive_test.py \
  --duties 20 \
  --spin-direction right \
  --servo-travel-ratio 0.5
```

기본 동작은 아래와 같다.

- DC 모터는 낮은 duty로 제자리 회전한다.
- 서보는 manual servo test와 동일하게 모든 채널을 home으로 보낸 뒤, channel 0번부터 7번까지 `max/50% -> min/50% -> home` 순서로 한 번씩 움직인다.
- 서보 sweep이 끝날 때까지 DC 모터 제자리 회전이 병렬로 유지된다.
- 서보 sweep이 끝나면 DC 모터를 정지하고 cleanup한다.
