# Jetson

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
  tests/     # 수동, bag, 통합, 시스템 테스트
```

## 문서 입구

- 운영 문서 목록은 [docs/README.md](docs/README.md)를 먼저 본다.
- 절차형 가이드는 [docs/guides/README.md](docs/guides/README.md)에 주제별로 묶어 둔다.
- ROS2 workspace 의존성과 검증은 [ros2_ws/README.md](ros2_ws/README.md)를 기준으로 한다.
- Docker 런타임은 [docker/README.md](docker/README.md)를 기준으로 한다.

## 메모

- ROS2 패키지는 `ros2_ws/src` 아래에 패키지 단위로 분리한다.
- `libs`는 너무 큰 잡동사니 폴더가 되지 않도록 주기적으로 정리한다.
- 패키지 전용 설정은 가능하면 각 패키지 안에 두고, 전역 설정만 `configs`에 둔다.
- 로봇 프로파일 선택/로딩은 `libs/config/robot_config.py`를 사용한다.
- 앱과 하드웨어 제어 라이브러리 사이의 use-case 계층은 `libs/services/`에 둔다.
- 배선과 같은 Jetson 운영 문서는 `docs/`에서 관리한다.
- Jetson에서 사용하는 고정 핀/채널 값의 원본은 [configs/hardware/pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py)에 둔다.
- 문서 값을 먼저 수정하지 말고, 핀 변경이 있으면 `pins.py`를 먼저 수정한 뒤 관련 문서를 맞춘다.
- `apps/`는 운영용 실행 프로그램만 둔다.
- `tests/manual/`은 사람이 붙어서 수행하는 하드웨어 검증 절차만 둔다.
- Bluetooth 스피커 재생에는 `pulseaudio-module-bluetooth`, `pulseaudio-utils`, BlueZ 도구 같은 시스템 패키지도 필요하다. 이 항목들은 pip가 아니라 apt 의존성이다.

## 주요 문서

- 팀원에게 전달할 D435i + RTAB-Map + YOLO depth 인수인계는 [docs/handoffs/D435i_RTABMap_YOLO_Depth_Handoff.md](docs/handoffs/D435i_RTABMap_YOLO_Depth_Handoff.md)를 참고한다.
- D435i ROS2 topic 변환 구조는 [docs/guides/29_D435i_ROS2_Topic_Pipeline_Guide.md](docs/guides/29_D435i_ROS2_Topic_Pipeline_Guide.md)를 참고한다.
- D435i 기반 RTAB-Map VSLAM 전체 흐름은 [docs/guides/33_D435i_RTABMap_VSLAM_Manual.md](docs/guides/33_D435i_RTABMap_VSLAM_Manual.md)를 참고한다.
- Jetson 카메라 publish + 노트북 시각화 구조는 [docs/guides/34_Jetson_Docker_Camera_to_Laptop_RTABMap_Guide.md](docs/guides/34_Jetson_Docker_Camera_to_Laptop_RTABMap_Guide.md)를 참고한다.
- Docker 기반 D435i topic 확인 증빙은 [assets/2026-04-15_jetson_docker_ros2_d435i_check/README.md](assets/2026-04-15_jetson_docker_ros2_d435i_check/README.md)를 참고한다.
- Jetson 실기기 bring-up 기록은 [docs/daily/2026-04-17/README.md](docs/daily/2026-04-17/README.md)를 참고한다.
- D435i native bring-up 절차는 [docs/guides/02_Jetson_D435i_Native_Bringup_Guide.md](docs/guides/02_Jetson_D435i_Native_Bringup_Guide.md)를 참고한다.
- D435i IMU HID 문제 기록은 [docs/notes/troubleshooting/2026-04-17_D435i_IMU_HID_Failure.md](docs/notes/troubleshooting/2026-04-17_D435i_IMU_HID_Failure.md)를 참고한다.
