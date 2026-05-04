# GPU 서버 세팅 가이드

SSAFY GPU 서버(JupyterHub) 에서 YOLO 학습 환경을 구축하고 학습을 실행하는 방법을 정리합니다.

---

## 서버 접속

- URL: `http://70.12.130.106/user/k14c205/lab`
- 터미널: 상단 **New ▼ → Terminal** 선택

---

## GPU 확인

```bash
nvidia-smi
```

- GPU 0~3 (NVIDIA L40S, 46GB VRAM × 4)
- **우리 팀은 Device 3 번만 사용** (다른 팀과 공유 서버)
- GPU 1 은 타 팀 사용 중일 수 있음 — 항상 `nvidia-smi` 로 확인 후 사용

---

## 최초 세팅 (처음 한 번만)

### 1. 레포 클론 및 브랜치 전환

```bash
cd ~
git clone <레포_URL>
cd S14P31C205
git switch <브랜치명>
```

### 2. 가상환경 생성

```bash
conda create -n turtle python=3.11 -y
conda init bash
source ~/.bashrc
conda activate turtle
```

> 터미널을 새로 열면 `conda activate turtle` 만 다시 실행하면 됩니다.

### 3. PyTorch 설치 (CUDA 12.8 호환)

```bash
pip install torch torchvision --index-url https://download.pytorch.org/whl/cu124
```

### 4. ultralytics + wandb 설치

```bash
pip install ultralytics wandb
```

### 5. 설치 확인

```bash
python -c "import torch; print(torch.cuda.is_available(), torch.cuda.device_count())"
# True 4 출력되어야 정상

python -c "from ultralytics import YOLO; print('OK')"
```

### 6. W&B 로그인

```bash
wandb login
# https://wandb.ai/authorize 에서 API 키 복사 → 붙여넣기
```

---

## 데이터셋 준비

데이터셋은 로컬에서 `package_for_gpu.py` 로 패키징한 tar.gz 파일을 사용합니다.

```bash
# 로컬에서 실행 (패키징)
python ai/scripts/dataset/package_for_gpu.py
```

### GPU 서버에서 압축 해제

tar.gz 파일을 JupyterHub 에 드래그 업로드한 뒤 프로젝트 안의 `ai/data/processed/` 로 풉니다.

```bash
mkdir -p ~/S14P31C205/ai/data/processed
tar xzf ~/dataset_gpu_YYYYMMDD.tar.gz -C ~/S14P31C205/ai/data/processed/
```

압축 해제 후 디렉토리 구조:

```text
~/S14P31C205/ai/data/processed/
├── _staging/{aihub,roboflow,taco}/images,labels/...
├── train.txt
├── val.txt
├── test.txt
└── unified_10cls.yaml
```

---

## 학습 실행

> ⚠️ **중요**: Ultralytics 는 `train.txt` 안의 상대경로를 yaml 의 `path` 기준이 아닌 **실행 위치(CWD) 기준**으로 해석합니다.
> yaml 의 `path` 를 절대경로로 수정할 필요 없이, **`train.txt` 가 있는 `ai/data/processed/` 디렉토리에서 실행**하면 됩니다.

### 테스트 실행 (1~2 에폭, W&B 없이)

```bash
conda activate turtle
cd ~/S14P31C205/ai/data/processed
python ~/S14P31C205/ai/scripts/train/train.py --exp 1 --epochs 2 --no-wandb
```

- GPU 3 잡혔는지 `nvidia-smi` 로 확인 (`CUDA:3` 출력되어야 정상)
- 에러 없이 에폭 테이블 나오면 본 학습 진행

### 본 학습 (백그라운드 실행)

```bash
conda activate turtle
cd ~/S14P31C205/ai/data/processed
mkdir -p ~/turtle/logs
nohup python ~/S14P31C205/ai/scripts/train/train.py --exp 1 > ~/turtle/logs/exp1.log 2>&1 &
# [1] {PID} 출력되면 정상
```

> `nohup` 사용 시 터미널/JupyterHub 연결이 끊겨도 학습이 계속 실행됩니다.

### 실험 번호

| 번호 | 모델    | imgsz | copy_paste | 설명                              |
| ---- | ------- | ----- | ---------- | --------------------------------- |
| 1    | yolo26s | 1280  | 0.0        | baseline (Jetson 배포 후보)       |
| 2    | yolo26m | 1280  | 0.0        | 모델 크기 효과 확인               |
| 3    | yolo26s | 1280  | 0.2        | cigarette/straw 보강 augmentation |
| 4    | yolo26m | 1280  | 0.2        | 상한선 확인                       |

---

## 모니터링

```bash
# 로그 실시간 확인
tail -f ~/turtle/logs/exp1.log

# GPU 사용률 확인
watch -n 5 nvidia-smi

# 실행 중인 프로세스 확인
ps -ef | grep k14c205
```

W&B 대시보드에서도 실시간으로 loss / mAP 확인 가능합니다.

---

## 프로세스 종료

```bash
# 프로세스 목록 확인
ps -ef | grep k14c205

# 강제 종료
kill -9 <PID>
```

> JupyterHub 종료 후에도 좀비 프로세스가 남을 수 있으니 반드시 확인 후 종료하세요.

---

## 결과 확인

학습 결과는 `~/turtle/runs/` 에 저장됩니다.

```
~/turtle/runs/
└── exp1_s640/
    ├── weights/
    │   ├── best.pt     ← val mAP 최고 시점 가중치
    │   └── last.pt     ← 마지막 에폭 가중치
    ├── results.csv     ← 에폭별 metric
    ├── results.png     ← 학습 곡선
    └── confusion_matrix.png
```
