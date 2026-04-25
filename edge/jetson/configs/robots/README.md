# robot configs

로봇 개체별로 달라지는 설정을 두는 디렉터리다.

예:

- encoder counts-per-revolution
- wheel diameter / wheel base
- servo trim
- sensor offset 또는 bias
- robot-specific pin assignment 또는 polarity override

현재 하드웨어 배선의 기본값은 `jetson/configs/hardware/pins.py`를 기준으로 한다.
다만 핀 배치나 방향 polarity도 로봇마다 달라질 수 있으므로, 로봇별 차이가 생기면 각 로봇 디렉터리 아래에 override 설정을 둔다.
측정된 캘리브레이션 결과도 각 로봇 디렉터리 아래에 둔다.

예상 구조:

```text
robot_a/
  calibration.yaml
robot_b/
  calibration.yaml
```

캘리브레이션 절차를 실행하는 스크립트는 `jetson/tests/manual/` 아래에 둔다.
현재 엔코더 캘리브레이션 스크립트는 `jetson/tests/manual/encoder/encoder_calibration.py`를 사용한다.
