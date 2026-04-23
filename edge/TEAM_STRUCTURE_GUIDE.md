# Edge 작업 구조 안내

## 결론

- `edge`는 로봇 온보드 영역을 담는 폴더다.
- 다만 코드를 한곳에 섞지 않고, `jetson / firmware / hardware`로 역할을 분리해서 관리한다.
- Jetson에서 실제로 실행되는 코드와 MCU 펌웨어, 하드웨어 설계 자료를 구분해 두어야 협업과 유지보수가 쉬워진다.

---

## 왜 이렇게 나눴는가

기존에는 `apps`, `common`, `config`, `robots`, `tests`처럼 일반 소프트웨어 구조에 가까운 형태였다.

하지만 이번 프로젝트는 단순 Jetson 앱이 아니라 아래 내용이 모두 포함된다.

- Jetson에서 실행되는 ROS2/자율주행/VSLAM 코드
- STM32 등 MCU에서 실행되는 펌웨어
- 기구/회로/BOM/CAD 같은 하드웨어 설계 자산

이 세 가지는 실행 위치와 빌드 방식이 다르기 때문에, 한 폴더에 섞어두면 나중에 관리가 어려워진다.

그래서 `edge` 아래를 아래처럼 분리했다.

---

## 현재 구조

```text
edge/
  README.md
  TEAM_STRUCTURE_GUIDE.md

  jetson/
    README.md
    ros2_ws/
      src/
    apps/
    libs/
      comm/
      control/
      core/
      utils/
      vision/
    configs/
      robots/
        robot_a/
        robot_b/
      calibration/
      rviz/
      maps/
    docker/
    scripts/
    tests/
      system/
      integration/
      bag/

  firmware/
    README.md
    stm32_motor/
    stm32_sensor/
    protocol/

  hardware/
    README.md
    mechanical/
    electrical/
    bom/
    cad/
```

---

## 폴더별 역할

### `edge/jetson`

Jetson에서 실제로 실행되는 코드만 둔다.

예시:
- ROS2 패키지
- launch/config
- 자율주행, VSLAM, 센서 bringup
- Docker 실행 환경
- Jetson 검증 스크립트
- 시스템 테스트

핵심 경로:
- `jetson/ros2_ws/src`
  - ROS2 패키지 위치
- `jetson/configs`
  - 로봇별 설정, calibration, rviz, map 관련 설정
  - 하드웨어 고정 핀/채널 값의 원본
- `jetson/tests`
  - bag 기반 테스트, 통합 테스트, 시스템 테스트
- `jetson/docs`
  - Jetson 운영 문서와 배선 설명

### `edge/firmware`

MCU에서 실행되는 코드만 둔다.

예시:
- STM32 모터 제어 코드
- STM32 센서 수집 코드
- Jetson ↔ MCU 통신 프로토콜

핵심 경로:
- `firmware/stm32_motor`
- `firmware/stm32_sensor`
- `firmware/protocol`

### `edge/hardware`

하드웨어 설계 자산만 둔다.

예시:
- 기구 설계
- 회로 설계
- BOM
- CAD
- Jetson 운영 문서가 아니라 설계 자산 중심 자료

핵심 경로:
- `hardware/mechanical`
- `hardware/electrical`
- `hardware/bom`
- `hardware/cad`

---

## 작업 기준

### Jetson 관련 작업

아래 작업은 `edge/jetson`에서 진행한다.

- D435i bringup
- ROS2 토픽 확인
- RTAB-Map / VSLAM
- Nav2
- Jetson Docker
- 센서/모터 연동용 상위 제어 코드

### 펌웨어 관련 작업

아래 작업은 `edge/firmware`에서 진행한다.

- STM32CubeIDE 프로젝트
- 모터 드라이버 제어
- IMU/센서 읽기
- 시리얼/CAN/UART 프로토콜 정의

### 하드웨어 관련 작업

아래 작업은 `edge/hardware`에서 진행한다.

- 회로 배선 자산
- 회로
- 기구 배치
- BOM 정리
- CAD 수정

---

## 역할 분담 제안

현재 `edge` 영역 작업자는 두 명이다.

- 이영현
  - `edge/jetson`
  - `edge/jetson/ros2_ws`
  - `edge/jetson/configs`
  - `edge/jetson/tests`
- 한용만
  - `edge/firmware`
  - `edge/hardware`
  - 필요 시 `edge/jetson/apps` 또는 Jetson 연동 코드 일부

물론 실제 작업 상황에 따라 겹칠 수는 있지만, 기본 경계는 이렇게 잡는 것이 충돌이 적다.

---

## 운영 규칙

1. Jetson 코드와 MCU 코드, 하드웨어 설계 파일을 한 폴더에 섞지 않는다.
2. ROS2 패키지는 가능하면 `jetson/ros2_ws/src` 아래 패키지 단위로 관리한다.
3. 전역 설정만 `jetson/configs`에 두고, 패키지 전용 설정은 각 패키지 내부 `config/`에 두는 것을 우선한다.
4. 공통 로직은 `jetson/libs`에 둘 수 있지만, 너무 커지면 별도 패키지나 모듈로 분리한다.
5. 로봇별 차이는 `jetson/configs/robots/robot_a`, `robot_b` 식으로 분리한다.
6. Jetson에서 사용하는 고정 핀/채널 값의 원본은 `jetson/configs/hardware/pins.py`로 통일한다.
7. 배선 문서는 `jetson/docs/hardware`에서 관리하고, 값 변경 시 문서보다 `pins.py`를 먼저 수정한다.

---

## 바로 다음에 할 일

- `jetson/ros2_ws/src` 아래에 실제 ROS2 패키지 생성
- `jetson/configs/robots` 아래에 로봇별 파라미터 정리
- `firmware/protocol`에 Jetson ↔ MCU 통신 형식 문서화
- `jetson/docs/hardware`에 Jetson 운영용 배선 문서 유지

---

## 한 줄 요약

앞으로 `edge`는 하나의 폴더지만, 실제 작업은 `jetson / firmware / hardware`로 나눠서 관리한다.
