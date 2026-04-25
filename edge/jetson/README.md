# jetson

## 결론

- `jetson`은 실제 로봇에 탑재된 Jetson에서 실행되는 소프트웨어만 담당한다.
- ROS2 패키지, launch, 파라미터, Docker, 실행 스크립트, 통합 테스트를 이 안에서 관리한다.

## 구조

```text
jetson/
  ros2_ws/   # ROS2 workspace
  apps/      # 비ROS 실행 앱 또는 서비스
  libs/      # 공통 라이브러리
  configs/   # 로봇별/센서별 설정
  docs/      # Jetson 실행/운영 문서
  scripts/   # 실행/설치/검증 스크립트
  docker/    # Jetson 컨테이너 관련 파일
  tests/     # manual, bag, integration, system 테스트
```

## 메모

- ROS2 패키지는 `ros2_ws/src` 아래에 패키지 단위로 분리한다.
- `libs`는 너무 큰 잡동사니 폴더가 되지 않도록 주기적으로 정리한다.
- 패키지 전용 설정은 가능하면 각 패키지 안에 두고, 전역 설정만 `configs`에 둔다.
- 로봇 프로파일 선택/로딩은 `libs/config/robot_config.py`를 사용한다.
- 배선과 같은 Jetson 운영 문서는 `docs/`에서 관리한다.
- Jetson에서 사용하는 고정 핀/채널 값의 원본은 [configs/hardware/pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py)에 둔다.
- 문서 값을 먼저 수정하지 말고, 핀 변경이 있으면 `pins.py`를 먼저 수정한 뒤 관련 문서를 맞춘다.
- `apps/`는 운영용 실행 프로그램만 둔다.
- `tests/manual/`은 사람이 붙어서 수행하는 하드웨어 검증 절차만 둔다.
- Bluetooth speaker playback also requires system packages such as `pulseaudio-module-bluetooth`, `pulseaudio-utils`, and BlueZ tools; these are apt dependencies, not pip requirements.
