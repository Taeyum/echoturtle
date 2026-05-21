# 환경 세팅 가이드

AI 모듈은 두 개의 런타임 환경을 사용합니다.

| 환경 | 파일 | 대상 | 이유 |
| --- | --- | --- | --- |
| 개발 | `environment.yml` | Windows 노트북 (RTX 4050/4070) | CUDA 버전 관리가 쉬운 Miniforge (conda) |
| 배포 | `requirements-jetson.txt` | Jetson Orin Nano (JetPack 6.x) | NVIDIA 전용 PyTorch wheel 필요 |

---

## 개발 (Windows + Miniforge)

### 1. Miniforge 설치

**다운로드**: <https://github.com/conda-forge/miniforge/releases/latest>
→ `Miniforge3-Windows-x86_64.exe`

**설치 시 체크 옵션**:

- ✅ **Create shortcuts** (기본)
- ✅ **Add Miniforge3 to my PATH environment variable** — 체크 권장. Git Bash / VSCode 터미널에서 바로 `conda` 인식.
- ⬜ **Register Miniforge3 as my default Python** — 다른 Python 있으면 꺼두기
- ✅ **Clear package cache upon completion** — 디스크 절약

설치 후 **열려있는 터미널 전부 닫고 재시작**.

> Miniconda / Anaconda가 이미 깔려있으면 제거하거나 하나로 통일 권장 (두 개 공존 시 PATH 충돌).

### 2. 설치 확인

```bash
conda --version                         # → conda 25.x.x
conda info | grep "base environment"    # → C:\Users\<사용자>\miniforge3
```

### 3. base 자동 활성화 끄기 (권장)

프롬프트에 매번 `(base)` 뜨는 게 성가시고 시스템 Python 충돌 방지.

```bash
conda config --set auto_activate false
```

터미널 재시작 → `(base)` 안 붙음. AI 작업할 때만 `conda activate turtle-ai`.

### 4. UTF-8 환경변수 설정 (한국어 Windows 필수)

Windows 한국어 로케일은 기본 인코딩이 cp949라 UTF-8로 저장된 yml/py 파일 파싱에 실패합니다.

1. `Win` → "환경 변수" 검색 → **시스템 환경 변수 편집**
2. **환경 변수(N)...** → 사용자 변수에서 **새로 만들기**
   - 변수 이름: `PYTHONUTF8`
   - 변수 값: `1`
3. 확인 → 확인 → 확인
4. **열려있는 터미널 전부 닫고 재시작**

확인:

```bash
echo $PYTHONUTF8   # → 1
```

### 5. 프로젝트 env 생성

프로젝트 루트(`S14P31C205/`)에서:

```bash
conda env create -f ai/env/environment.yml
```

- **20~40분 소요** (PyTorch + CUDA + Jupyter ≈ 5 GB)
- 중간에 멈춘 듯 보여도 **Ctrl+C 금지**
- 실패하면 `conda clean --index-cache -y` 후 재시도

### 6. 활성화 및 GPU 확인

```bash
conda activate turtle-aiㅅ]
python -c "import torch; print('CUDA:', torch.cuda.is_available())"
# → CUDA: True
```

### 업데이트 (의존성 변경 시)

```bash
conda env update -f ai/env/environment.yml --prune
```

---

## 배포 (Jetson + venv)

`requirements-jetson.txt` 상단의 주석 참조. PyTorch는 NVIDIA 공식 wheel로 설치해야 하며, 단순한 `pip install -r`로는 안 됩니다.

핵심 단계:
1. venv 생성
2. NVIDIA JetPack용 PyTorch/torchvision wheel 설치
3. `pip install -r ai/env/requirements-jetson.txt`
4. RealSense는 librealsense 소스 빌드

---