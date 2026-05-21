# 서보 수동 테스트

PCA9685를 통해 서보 모터를 수동 시험하는 디렉터리다.

## 기본 설정

- Jetson I2C와 PCA9685가 연결되어 있어야 한다
- 서보 전원은 외부 전원을 사용하는 것을 권장한다
- Jetson GND와 서보 전원 GND는 공통이어야 한다

## 사용법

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

## 수영 모션

DC 모터와 연결하지 않고 서보만 따로 움직이는 모션 테스트는 아래 스크립트를 사용한다.
앞발 4개 서보(`front_left_x`, `front_left_y`, `front_right_x`, `front_right_y`)와
뒷발 X 서보(`rear_left_x`, `rear_right_x`)를 사용한다.
한 사이클을 phase `0.0~1.0`로 나눈다. keyframe은 멈추는 지점이 아니라 지나가는 기준점으로
사용하며, 구간 사이 속도가 끊기지 않도록 주기적 Catmull-Rom 보간을 사용한다.

```bash
sudo .venv/bin/python jetson/tests/manual/servo/front_flipper_swim_motion.py
```

기본 동작은 앞발을 펼친 뒤 뒤쪽까지 크게 미는 power stroke를 길고 느리게 만들고,
Y축으로 팔을 살짝 접거나 들어 올린 다음 빠르게 앞으로 복귀하는 recovery stroke를 만든다.
뒷발은 X축만 있으므로 같은 cycle을 기준으로 좌우 대칭 sine 왕복을 한다.
시작 전에는 별도 준비 자세로 3초 대기한다. 기본 준비 자세는 `x`를 앞으로 최대로 보내고,
`y`도 들어 올리는 방향으로 최대 amplitude만큼 이동한다.

중심값과 amplitude 기본값은 서보 설정의 `min_angle`, `max_angle`, `home_angle`에서 자동 계산한다.
기본 중심값은 `home_angle`이고, 기본 amplitude는 해당 중심에서 min/max까지 안전하게 갈 수 있는
작은 쪽 거리다.

기본값:

```bash
cycle_sec=3.0
center_mode=home
x_amp=auto
y_amp=auto
rear_x_amp=auto
invert_x_left=-1
invert_x_right=-1
rear_phase_offset=0.5
prepare_sec=3.0
```

중심값을 min/max의 중앙값으로 쓰고 싶으면:

```bash
sudo .venv/bin/python jetson/tests/manual/servo/front_flipper_swim_motion.py \
  --center-mode range-mid
```

특정 중심값이나 amplitude는 옵션으로 직접 덮어쓸 수 있다.

먼저 앞뒤 젓기만 작게 확인하려면:

```bash
sudo .venv/bin/python jetson/tests/manual/servo/front_flipper_swim_motion.py \
  --x-amp 15 \
  --y-amp 0 \
  --cycles 2
```

Y축 펼침/접힘을 키우려면:

```bash
sudo .venv/bin/python jetson/tests/manual/servo/front_flipper_swim_motion.py \
  --x-amp 25 \
  --y-amp 35
```

뒷발 움직임을 끄고 앞발만 보려면:

```bash
sudo .venv/bin/python jetson/tests/manual/servo/front_flipper_swim_motion.py --no-rear
```

뒷발 X 움직임을 키우거나 phase를 바꾸려면:

```bash
sudo .venv/bin/python jetson/tests/manual/servo/front_flipper_swim_motion.py \
  --rear-x-amp 30 \
  --rear-phase-offset 0.25
```

서보 장착 방향이 반대면 해당 축 invert 값을 바꾼다. 현재 앞발 X축은 실제 장착 방향에
맞춰 기본값이 `-1`이다.

```bash
sudo .venv/bin/python jetson/tests/manual/servo/front_flipper_swim_motion.py \
  --invert-x-left 1 \
  --invert-y-right -1
```

2회만 실행하고 종료:

```bash
sudo .venv/bin/python jetson/tests/manual/servo/front_flipper_swim_motion.py --cycles 2
```

준비 자세 대기를 생략하려면:

```bash
sudo .venv/bin/python jetson/tests/manual/servo/front_flipper_swim_motion.py --prepare-sec 0
```
