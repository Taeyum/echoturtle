# robot profiles

로봇별 설정 프로파일을 두는 디렉터리다.

실제 Jetson 런타임은 `jetson/configs/robot.yaml`을 먼저 읽고, 그 안의 `selected_profile` 값으로 사용할 프로파일을 고른다.

```yaml
selected_profile: default
```

## Structure

```text
jetson/configs/
  robot.yaml
  sounds.yaml
  sounds/
  robots/
    default.yaml
    robot_a.yaml
    robot_b.yaml
```

## Profiles

- `default.yaml`: 개발 기준 설정. 릴레이와 스피커가 모두 켜져 있다.
- `robot_a.yaml`: 릴레이만 있는 로봇 설정.
- `robot_b.yaml`: 스피커만 있는 로봇 설정.

로봇을 바꿀 때는 `jetson/configs/robot.yaml`의 `selected_profile`만 바꾼다.

## Robot-Specific Values

로봇별로 달라질 수 있는 값은 각 프로파일 YAML에 둔다.

- wheel diameter / wheel base
- motor speed limit
- encoder counts-per-revolution
- servo trim
- sensor offset 또는 bias
- relay / speaker capability
- robot-specific pin assignment 또는 polarity override

현재 하드웨어 배선의 기본값은 `jetson/configs/hardware/pins.py`를 기준으로 한다.
핀 배치나 방향 polarity가 로봇마다 달라지면 해당 프로파일에 override 설정을 추가한다.

## Sounds

음원은 기본적으로 `jetson/configs/sounds/` 한 곳에서 관리한다.
행동별 음원 매핑은 `jetson/configs/sounds.yaml`에 둔다.

음원 파일은 로컬 자산으로 보고 git에 올리지 않는다.
`*.mp3`, `*.wav`, `*.ogg`는 `.gitignore`에서 제외한다.

## Manual Tests

Manual scripts read `jetson/configs/robot.yaml` by default.

```bash
python3 jetson/tests/manual/speaker/speaker_test.py --test-sound
```

다른 프로파일 selector 파일을 테스트하려면 `--config`를 명시한다.

```bash
python3 jetson/tests/manual/speaker/speaker_test.py \
  --config jetson/configs/robot.yaml \
  --test-sound
```

캘리브레이션 절차를 실행하는 스크립트는 `jetson/tests/manual/` 아래에 둔다.
현재 엔코더 캘리브레이션 스크립트는 `jetson/tests/manual/encoder/encoder_calibration.py`를 사용한다.
