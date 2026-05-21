# 데이터셋 수집 가이드

> ⚠️ **이 디렉토리는 git에 추적되지 않습니다.** 용량이 수십~수백 GB에 달하므로 각자 로컬에 다운로드받아야 합니다. 이 README만 git에 추적되며, 팀원이 동일한 데이터셋을 재현할 수 있도록 수집 방법을 문서화합니다.

---

## 디렉토리 구조

```
data/
├── README.md              # 이 파일 (git 추적)
├── raw/                   # 원본 데이터셋 (gitignore)
│   ├── taco/              # TACO 원본 (COCO JSON + 이미지)
│   └── aihub/             # AI Hub 국내 데이터셋
└── processed/             # YOLO 포맷 변환본 (gitignore)
    ├── images/
    │   ├── train/
    │   ├── val/
    │   └── test/
    └── labels/
        ├── train/
        ├── val/
        └── test/
```

---

## 1. TACO 데이터셋

**용량**: 약 2-3 GB (~1,500장, ~4,800 annotations)
**라이선스**: CC BY 4.0
**공식 사이트**: http://tacodataset.org

### 다운로드 방법

```bash
# 방법 A: 공식 스크립트 사용
cd ai/data/raw
git clone https://github.com/pedropro/TACO.git taco
cd taco
python3 download.py
```

또는 자동화 스크립트 (프로젝트에서 제공):

```bash
python ai/scripts/dataset/download_taco.py
```

### 예상 구조

```
data/raw/taco/
├── annotations.json       # COCO 포맷
└── data/                  # 이미지 (batch_1/ ~ batch_15/)
    ├── batch_1/
    │   ├── 000000.jpg
    │   └── ...
    └── ...
```

---

## 2. AI Hub 국내 데이터셋

**용량**: 수십~수백 GB 예상
**라이선스**: AI Hub 이용 약관 (계정 필요)
**공식 사이트**: https://www.aihub.or.kr

### 다운로드 방법

1. AI Hub 계정 생성 및 데이터셋 사용 신청 (승인 대기 필요)
2. 다운로드 받은 파일을 `data/raw/aihub/` 아래에 압축 해제

> ℹ️ 구체적 데이터셋 후보는 Week 1에 조사하여 확정 예정. 확정 후 이 섹션 업데이트.

---

## 3. 전처리 (YOLO 포맷 변환)

TACO는 COCO JSON 포맷이므로 YOLO 텍스트 포맷으로 변환이 필요합니다.

```bash
# TACO 슈퍼카테고리 → 프로젝트 8클래스 매핑 + 변환
python ai/scripts/dataset/taco_to_yolo.py

# train/val/test 분할 (80/10/10)
python ai/scripts/dataset/split_dataset.py
```

변환 결과는 `data/processed/` 아래에 생성됩니다 (YOLO 표준 구조).

---

## 4. 클래스 매핑

자세한 클래스 정의는 [ai_feature_spec_v2.md](../docs/ai_feature_spec_v2.md) 참조.

**Phase 1 (TACO 슈퍼카테고리 기반, 8클래스 + 기타)**

| 클래스 ID | 클래스명 | TACO 슈퍼카테고리 | 처리 방식 |
|---|---|---|---|
| 0 | 담배 | Cigarette | 흡입 |
| 1 | 병뚜껑 | Bottle cap | 흡입 |
| 2 | 비닐봉투 및 포장지 | Plastic bag & wrapper | 흡입 |
| 3 | 종이 | Paper | 흡입 |
| 4 | 병 | Bottle | 밀기 |
| 5 | 캔 | Can | 밀기 |
| 6 | 컵 | Cup | 밀기 |
| 7 | 플라스틱 용기 | Plastic container | 밀기 |
| 8 | 기타 | (Other plastic / confidence 저하 탐지) | Depth 기반 |
