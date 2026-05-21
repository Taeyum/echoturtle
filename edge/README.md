# 엣지

## 결론

- `edge`는 Jetson에서 동작하는 런타임 코드와, 그 런타임과 직접 연결되는 노트북/하드웨어 자산을 함께 관리하는 폴더다.
- Jetson 실행 코드는 `jetson/`, 노트북 RTAB-Map 실행 묶음은 `laptop/`, 설계 자료는 `hardware/`에 둔다.
- 두 명이 함께 작업하더라도 역할 경계가 보이도록 폴더를 분리해 두는 것이 핵심이다.

## 구조

```text
edge/
  jetson/      # Jetson에서 실행되는 코드, ROS2 워크스페이스, 설정, 테스트
  laptop/      # Jetson ROS2 토픽을 받아 노트북에서 실행하는 도구와 문서
  firmware/    # STM32 등 MCU 펌웨어와 통신 프로토콜
  hardware/    # 기구/회로/BOM/CAD 자산
```

## 권장 역할 분담

- 이영현
  - `jetson/ros2_ws`
  - `jetson/configs`
  - `jetson/tests`
- 한용만
  - `firmware/`
  - `hardware/`
  - 필요 시 `jetson/apps` 또는 하드웨어 연동 코드

## 메모

- Jetson 문서는 [jetson/docs/README.md](jetson/docs/README.md)를 입구로 삼는다.
- Jetson 카메라 토픽을 노트북 RTAB-Map에서 받을 때는 [laptop/README.md](laptop/README.md)를 본다.
- ROS2 패키지는 `jetson/ros2_ws/src` 아래에 만든다.
- 현재 Jetson이 사용할 로봇 프로파일은 `jetson/configs/robot.yaml`의 `selected_profile`로 고르고, 실제 프로파일 값은 `jetson/configs/robots` 아래에 둔다.
- Jetson 코드와 MCU 코드, 설계 파일을 한 폴더에 섞어 두지 않는다.
- Jetson에서 사용하는 고정 핀/채널 값의 원본은 `jetson/configs/hardware/pins.py`에 두고, 운영 문서는 `jetson/docs/`에서 관리한다.
