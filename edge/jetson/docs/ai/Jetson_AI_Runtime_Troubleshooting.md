# Jetson AI Runtime Troubleshooting

날짜: 2026-05-19  
범위: Jetson ROS2 AI runtime, RealSense/YOLO/TensorRT 실행 환경

## 목표

이 문서는 Jetson에서 `trashbot_perception` AI pipeline을 실행할 때 발생한 Python runtime, PyTorch, Ultralytics, `cv_bridge` 문제를 정리한다.

특히 아래 상황을 다룬다.

```text
ros2 launch trashbot_perception ai_pipeline.launch.py
  -> realsense_3d_publisher 실행
  -> Ultralytics YOLO wrapper로 TensorRT engine 로드
  -> Jetson CUDA/PyTorch 환경 문제 발생
```

## 기본 전제

`ros2 launch`로 실행되는 Python entrypoint가 어떤 Python을 보는지 먼저 확인해야 한다.

```bash
head -1 /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/trashbot_perception/lib/trashbot_perception/realsense_3d_publisher
```

출력이 아래와 같으면 ROS2 entrypoint는 시스템 Python을 사용한다.

```text
#!/usr/bin/python3
```

이 경우 `.venv`에 `torch`, `ultralytics`가 설치되어 있어도 `ros2 launch`에서는 보이지 않는다. `ros2 launch`로 실행하려면 `/usr/bin/python3` 기준의 Python 환경도 맞춰야 한다.

## 증상 1: `No module named 'ultralytics'`

로그:

```text
[trash_detector] 시작 실패: No module named 'ultralytics'
```

의미:

```text
ros2 launch로 실행되는 Python 환경에 ultralytics가 설치되어 있지 않음
```

확인:

```bash
python3 -c "from ultralytics import YOLO; print('ultralytics ok')"
```

설치:

```bash
python3 -m pip install --user ultralytics --no-deps
```

`--no-deps`를 붙이는 이유는 `ultralytics` 설치 과정에서 일반 PC용 `torch`가 같이 설치되는 것을 막기 위해서다. Jetson에서는 `torch`를 별도로 Jetson용 wheel로 설치해야 한다.

## 증상 2: `cv_bridge`에서 `_ARRAY_API not found`

로그:

```text
AttributeError: _ARRAY_API not found
```

의미:

```text
pip install 과정에서 numpy 2.x가 설치되어 ROS Humble cv_bridge와 충돌
```

ROS Humble의 `cv_bridge`는 보통 numpy 1.x 기준으로 빌드되어 있다. `ultralytics`나 `torch` 설치 중 numpy가 2.x로 올라가면 깨질 수 있다.

복구:

```bash
python3 -m pip install --user "numpy<2"
```

확인:

```bash
python3 -c "import numpy; print(numpy.__version__)"
python3 -c "from cv_bridge import CvBridge; print('cv_bridge ok')"
```

기대:

```text
1.x.x
cv_bridge ok
```

## 증상 3: `The NVIDIA driver on your system is too old`

로그:

```text
RuntimeError: The NVIDIA driver on your system is too old (found version 12060).
```

의미:

```text
Jetson용 PyTorch가 아니라 일반 PC용 PyTorch wheel이 설치되어 CUDA 초기화 실패
```

확인:

```bash
python3 -c "import torch; print(torch.__version__, torch.version.cuda, torch.__file__)"
```

문제가 있을 때는 보통 `/home/jetson/.local/lib/python3.10/site-packages/torch/...`에 잘못 설치된 일반 torch가 잡힌다.

잘못 설치된 torch 제거:

```bash
python3 -m pip uninstall -y torch torchvision torchaudio
```

제거 후:

```bash
python3 -c "import torch; print(torch.__version__)"
```

아래처럼 나오면 일반 torch 제거는 완료된 상태다.

```text
ModuleNotFoundError: No module named 'torch'
```

## Jetson용 PyTorch 설치 흐름

Jetson에서는 아래 명령을 사용하지 않는다.

```bash
python3 -m pip install torch torchvision
```

이 명령은 일반 PC용 wheel을 설치할 수 있어 Jetson CUDA와 맞지 않을 수 있다.

Jetson/JetPack 버전에 맞는 wheel을 사용해야 한다. 이번 테스트에서는  Jetson용 PyTorch wheel을 먼저설치한 뒤 cuDSS를 설치했다.

### 1. Jetson용 torch wheel 설치

Jetson용 PyTorch wheel과 torchvision wheel을 설치한다. wheel 경로나 URL은 JetPack/Python 버전에 맞는 것을 사용한다.

형식:

```bash
python3 -m pip install --user /path/to/torch-2.11.0*.whl
python3 -m pip install --user /path/to/torchvision-0.26.0*.whl
```

또는:

```bash
python3 -m pip install --user "<torch-2.11.0-jetson-wheel-url>"
python3 -m pip install --user "<torchvision-0.26.0-jetson-wheel-url>"
```

### 2. cuDSS 설치

```bash
cd /home/jetson/S14P31C205

sudo apt update

wget https://developer.download.nvidia.com/compute/cudss/0.7.1/local_installers/cudss-local-tegra-repo-ubuntu2204-0.7.1_0.7.1-1_arm64.deb

sudo dpkg -i cudss-local-tegra-repo-ubuntu2204-0.7.1_0.7.1-1_arm64.deb
sudo cp /var/cudss-local-tegra-repo-ubuntu2204-0.7.1/cudss-*-keyring.gpg /usr/share/keyrings/
sudo apt update
sudo apt-get install -y libcudss0-cuda-12
sudo ldconfig

sudo ln -sf /usr/lib/aarch64-linux-gnu/libcudss/12/libcudss.so.0.7.1 /usr/lib/aarch64-linux-gnu/libcudss.so.0
sudo ldconfig
```

각 단계 의미:

| 명령 | 의미 |
|---|---|
| `dpkg -i ...deb` | NVIDIA cuDSS local apt repository 등록 |
| `cp ...keyring.gpg` | apt가 저장소를 신뢰할 수 있도록 GPG key 등록 |
| `apt update` | 새 저장소의 패키지 목록 갱신 |
| `apt-get install libcudss0-cuda-12` | 실제 cuDSS runtime library 설치 |
| `ldconfig` | 새 공유 라이브러리를 시스템 캐시에 반영 |
| `ln -sf ... libcudss.so.0` | PyTorch가 찾는 이름으로 cuDSS symlink 생성 |

### 3. Ultralytics 설치

`ultralytics`는 torch를 다시 덮어쓰지 않게 `--no-deps`로 설치한다.

```bash
python3 -m pip install --user ultralytics --no-deps
```

## 최종 확인

```bash
python3 -c "
import torch, torchvision
print(f'PyTorch: {torch.__version__}')
print(f'torchvision: {torchvision.__version__}')
print(f'CUDA available: {torch.cuda.is_available()}')
print(f'Device: {torch.cuda.get_device_name(0)}' if torch.cuda.is_available() else 'CPU only')
"

python3 -c "import numpy; print(numpy.__version__)"
python3 -c "from cv_bridge import CvBridge; print('cv_bridge ok')"
python3 -c "from ultralytics import YOLO; print('ultralytics ok')"
```

기대 결과:

```text
PyTorch: 2.11.0
torchvision: 0.26.0
CUDA available: True
Device: Orin
1.x.x
cv_bridge ok
ultralytics ok
```

## 정상 실행 확인

```bash
source /opt/ros/humble/setup.bash
source /home/jetson/S14P31C205/edge/jetson/ros2_ws/install/setup.bash

ros2 launch trashbot_perception ai_pipeline.launch.py \
  model:=/home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine \
  imgsz:=1024 \
  conf:=0.15 \
  no_display:=false \
  enable_snapshot:=true
```

정상 로그 예:

```text
[realsense_3d_publisher]: 모델: /home/jetson/S14P31C205/ai/models/engines/d2_yolo26s_1024_fp16.engine conf=0.15 imgsz=1024 device=cuda ...
Loading ...d2_yolo26s_1024_fp16.engine for TensorRT inference...
[TRT] [I] Loaded engine size: ...
```

