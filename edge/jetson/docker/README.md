# Jetson Docker 런타임

## 결론

- 이 폴더는 Jetson에서 ROS2 Humble 기반 개발 컨테이너를 띄우기 위한 초기 스캐폴딩이다.
- 목표는 **Jetson 호스트는 최소 환경만 유지하고**, ROS2/D435i/VSLAM 실행 환경은 컨테이너로 고정하는 것이다.
- 현재 초안은 **D435i 확인과 ROS2 작업 시작**에 맞춘 최소 구성이며, 이후 RTAB-Map/Nav2에 맞게 확장하면 된다.

## 구성 파일

- `Dockerfile`
  - ROS2 Humble 기반 Jetson 개발 이미지
- `docker-compose.yml`
  - host network, `/dev`, X11, workspace mount를 포함한 실행 설정
- `ros_entrypoint.sh`
  - ROS 환경과 workspace를 자동 source하는 entrypoint
- `.dockerignore`
  - 불필요한 빌드 컨텍스트 제외

## 빠른 시작

### 1. 이미지 빌드

```bash
cd edge/jetson/docker
docker compose build
```

### 2. 컨테이너 실행

```bash
cd edge/jetson/docker
xhost +local:docker
docker compose up -d
docker compose exec jetson-dev bash
```

### 3. 컨테이너 안에서 D435i 확인

```bash
bash /workspace/edge/jetson/scripts/run_d435i_rgbd_camera.sh 640x480x15 640x480x15 false
```

다른 터미널에서:

```bash
docker compose exec jetson-dev bash
bash /workspace/edge/jetson/scripts/check_d435i_topics.sh
```

## 주의할 점

- 호스트에서 먼저 D435i 장치 인식이 되어야 한다.
- 컨테이너가 하드웨어 문제를 해결해주지는 않는다.
- `realsense2_camera` 패키지는 arm64 환경 차이에 따라 apt 설치 성공 여부가 달라질 수 있다.
- apt 설치가 안 되면 다음 단계에서 `realsense-ros`를 workspace source build로 전환하면 된다.

## 현재 범위

- ROS2 Humble 개발 환경
- Jetson용 host network 기반 실행
- `/dev` 장치 접근
- GUI 도구 사용을 위한 X11 전달

## 다음 확장 후보

- `realsense-ros` source build Docker stage
- RTAB-Map 패키지 포함 이미지
- robot-specific compose override
- devcontainer 설정
