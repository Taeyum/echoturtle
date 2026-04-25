# servo

PCA9685를 통해 서보 모터를 수동 시험하는 디렉터리다.

## Default Setup

- Jetson I2C와 PCA9685가 연결되어 있어야 한다
- 서보 전원은 외부 전원을 사용하는 것을 권장한다
- Jetson GND와 서보 전원 GND는 공통이어야 한다

## Usage

기본 실행:

```bash
sudo .venv/bin/python jetson/tests/manual/servo/servo_test.py
```

현재 `servo_test.py`는 `ServoDriveController`를 통해 PCA9685 채널 0번부터 7번까지 한 개씩 순서대로 점검한다.

기본 동작은 먼저 모든 서보를 동시에 `home`으로 보낸 뒤, 각 서보를 하나씩 `max/50% -> min/50% -> home` 순서로 움직인다.
`max/50%`, `min/50%`는 home 위치에서 max/min 끝각 방향으로 50%만 이동한다는 뜻이며, 기본 `--travel-ratio` 값은 `0.5`다.
각 서보가 마지막 `home` 위치에 도달할 시간을 준 뒤 바로 다음 채널의 `max/50%` 이동을 시작한다.

예를 들어 기본 설정이 `min=0`, `home=90`, `max=180`이면 전체 `90` 정렬 후 각 채널의 실제 테스트 각도는 `135 -> 45 -> 90`이다.

비율을 바꾸고 싶으면 아래처럼 실행한다.

```bash
sudo .venv/bin/python jetson/tests/manual/servo/servo_test.py --travel-ratio 0.3
```
