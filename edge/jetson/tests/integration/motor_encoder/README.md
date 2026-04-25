# motor_encoder

DC 모터를 실제로 구동하면서 좌/우 엔코더 count가 어떻게 변하는지 확인하는 통합 테스트다.

손으로 바퀴를 돌리는 raw encoder console보다 실제 주행 상황에 가까운 count, cps, A/B state, invalid transition을 볼 수 있다.

## Usage

기본 실행:

```bash
sudo .venv/bin/python jetson/tests/integration/motor_encoder/motor_encoder_test.py
```

기본 동작:

- duty `20%`, `30%`
- maneuver `forward`, `reverse`
- 각 maneuver `3초` 유지
- `0.1초`마다 encoder sample 출력
- maneuver마다 encoder count reset 후 summary 출력

제자리 회전까지 포함:

```bash
sudo .venv/bin/python jetson/tests/integration/motor_encoder/motor_encoder_test.py \
  --maneuvers forward,reverse,spin_left,spin_right
```

더 짧게 확인:

```bash
sudo .venv/bin/python jetson/tests/integration/motor_encoder/motor_encoder_test.py \
  --duties 20 \
  --duration 2
```

edge callback이 의심되면 polling 진단을 같이 켠다.

```bash
sudo .venv/bin/python jetson/tests/integration/motor_encoder/motor_encoder_test.py --poll
```

## Output

- `count`: 현재 maneuver 시작 이후 누적 엔코더 count
- `delta`: 직전 sample 대비 count 변화량
- `cps`: counts per second
- `state`: A/B raw state, 예: `00`, `01`, `10`, `11`
- `invalid`: quadrature 순서상 유효하지 않은 전이 횟수

정상이라면 forward에서 좌/우 count가 같은 방향으로 증가하거나 감소해야 한다.
부호가 반대라면 해당 엔코더 방향 보정 또는 A/B 배선 순서를 확인한다.
