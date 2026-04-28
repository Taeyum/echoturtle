# Jetson + Docker + ROS2 + D435i + RTAB-Map 가이드

## 결론

- 현재 기준으로 가장 안전한 시작 조합은 **JetPack 6.1 + Ubuntu 22.04 + Docker + ROS 2 Humble + D435i + 이후 RTAB-Map**이다.
- 핵심은 기능을 한 번에 다 붙이는 것이 아니라, **호스트 확인 -> Docker -> ROS2 -> D435i -> RTAB-Map** 순서로 단계별 검증하는 것이다.
- 특히 Jetson에서는 **버전 호환성**, **장치 접근 권한**, **시간 동기화**, **TF 좌표계**가 가장 많이 문제를 만든다.

## 1. 권장 스택

짧게 정의하면:

- `JetPack`: Jetson용 운영체제와 드라이버 묶음
- `ROS 2 Humble`: Ubuntu 22.04 기준 로봇 소프트웨어 프레임워크
- `D435i`: RGB-D 카메라와 IMU가 같이 들어있는 센서
- `RTAB-Map`: 카메라로 지도 생성과 위치 추정을 수행하는 SLAM 패키지

권장 조합:

- Jetson 호스트: `JetPack 6.1`
- 호스트 OS 축: `Ubuntu 22.04`
- 컨테이너: `Docker + NVIDIA Container Toolkit`
- ROS: `ROS 2 Humble`
- 센서: `Intel RealSense D435i`
- SLAM 다음 단계: `RTAB-Map`

이 조합을 권장하는 이유는 `Ubuntu 22.04`와 `ROS 2 Humble`이 공식 지원 축으로 가장 자연스럽게 맞기 때문이다.

## 2. 전체 작업 순서

### 1단계. Jetson 호스트 상태 확인

먼저 확인할 것:

- JetPack / L4T 버전
- Docker 설치 여부
- NVIDIA Container Toolkit 설치 여부
- D435i USB 인식 여부

핵심:

- 이 단계는 **Jetson 본체가 기본적으로 정상인지** 확인하는 단계다.
- 호스트에서 장치가 안 보이면 Docker 안에서도 보통 안 된다.

### 2단계. Docker 런타임 준비

확인할 것:

- Docker 엔진
- NVIDIA Container Toolkit
- Jetson GPU/장치 접근이 가능한지

핵심:

- Docker는 환경을 고정하는 도구다.
- 하지만 USB 장치, `/dev`, GUI, 네트워크 설정은 컨테이너 실행 옵션으로 따로 열어줘야 한다.

### 3단계. 컨테이너 안에 ROS 2 Humble 구성

확인할 것:

- Ubuntu 22.04 기반 이미지 사용
- `ROS 2 Humble` 설치
- `colcon` 워크스페이스 준비

핵심:

- Jetson 호스트와 컨테이너의 Ubuntu 축이 크게 어긋나면 나중에 패키지 호환 문제가 생기기 쉽다.
- 처음에는 최소 패키지로 시작하고, 나중에 필요한 것만 추가하는 것이 안전하다.

### 4단계. D435i 단독 검증

먼저 할 것:

- `realsense-viewer` 또는 장치 인식 확인
- `realsense2_camera` 실행
- color / depth / imu 토픽 확인

핵심:

- D435i는 먼저 **카메라 자체가 되는지** 확인해야 한다.
- 카메라 토픽이 안정적으로 뜨기 전에는 RTAB-Map으로 넘어가면 안 된다.

### 5단계. RTAB-Map 연결

확인할 것:

- RGB 토픽
- depth 토픽
- camera info
- TF
- IMU 토픽

핵심:

- RTAB-Map 단계에서 제일 많이 깨지는 부분은 **시간 동기화**, **TF**, **IMU 프레임**, **카메라 프레임 이름**이다.
- 처음에는 해상도와 FPS를 낮춰서 시작하는 것이 안전하다.

## 3. 왜 이 순서가 중요한가

Jetson 환경에서는 아래가 한꺼번에 엮인다.

- 운영체제 버전
- 드라이버
- Docker 런타임
- ROS 패키지 버전
- RealSense 드라이버
- SLAM 패키지

이걸 한 번에 붙이면, 문제가 생겼을 때 원인을 분리하기 어렵다.

그래서 순서를 아래처럼 끊는 것이 좋다.

1. Jetson이 정상인가
2. Docker가 정상인가
3. ROS 2가 정상인가
4. D435i가 정상인가
5. RTAB-Map이 정상인가

## 4. 주의해야 할 호환성 위험

| 항목 | 권장 기준 | 주의점 |
| --- | --- | --- |
| JetPack / L4T | JetPack 6.1 / L4T 36.4 | JetPack 5.x와 6.x 혼용 금지 |
| Ubuntu 축 | 22.04 | 20.04와 22.04 섞으면 의존성 꼬일 수 있음 |
| ROS 2 | Humble | Humble은 22.04 축에서 가장 자연스러움 |
| Docker runtime | NVIDIA Container Toolkit 설정 완료 | 런타임 미설정 시 GPU/장치 접근 문제 |
| librealsense | Jetson 공식 문서 기준 버전 고정 | 커널/USB 조합에 따라 인식 실패 가능 |
| realsense-ros | 사용 중인 librealsense와 맞는 릴리스 | 래퍼와 SDK 버전 불일치 주의 |
| RTAB-Map | Humble 기반 패키지 | TF/시간 동기/IMU 프레임 문제 빈번 |

## 5. 지금 프로젝트 기준 추천

- Docker는 **Jetson 개발 환경의 기준**으로 잡는 것이 맞다.
- ROS 2는 `Humble`을 우선 기준으로 잡는다.
- D435i는 먼저 단독으로 안정화한다.
- RTAB-Map은 그다음 단계로 붙인다.
- Isaac ROS는 나중에 성능 비교 대상으로 검토할 수 있지만, 지금은 `D435i bring-up + RTAB-Map`이 우선이다.

## 6. 바로 실행해야 할 최소 체크리스트

- JetPack 버전 확인
- Docker / NVIDIA runtime 확인
- ROS 2 Humble 컨테이너 준비
- D435i 장치 인식 확인
- color / depth / imu 토픽 확인
- RTAB-Map 연결 전 TF와 시간 동기 점검

## 7. 한 줄 요약

Jetson에서는 **버전을 먼저 맞추고**, Docker 안에 `ROS 2 Humble + D435i`를 안정적으로 올린 뒤, 마지막에 RTAB-Map으로 넘어가는 것이 가장 안전하다.
