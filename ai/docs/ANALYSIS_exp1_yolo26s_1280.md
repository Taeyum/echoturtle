# [exp1_yolo26s_1280 학습 결과 분석](https://wandb.ai/jh-gadak-/turtle-yolo/runs/t464nliv/logs?nw=nwuserjhgadak)

> 모델: yolo26s | 해상도: 1280 | 학습 시간: 약 17시간 | GPU: NVIDIA (device=3)

---

## 목차
1. [실험 설정 요약](#1-실험-설정-요약)
2. [데이터셋 분석](#2-데이터셋-분석)
3. [학습 곡선](#3-학습-곡선)
4. [클래스별 성능](#4-클래스별-성능)
5. [Confusion Matrix](#5-confusion-matrix)
6. [PR / F1 Curve](#6-pr--f1-curve)
7. [검증 이미지 예측 결과](#7-검증-이미지-예측-결과)
8. [결론 및 다음 액션](#8-결론-및-다음-액션)

---

## 1. 실험 설정 요약

| 파라미터 | 값 | 비고 |
|---|---|---|
| model | yolo26s.pt | COCO pretrained |
| imgsz | 1280 | 고해상도 (담배 등 소형 객체 대응) |
| epochs | 100 | patience=30 (early stopping) |
| batch | 16 | nbs=64 → 실제 lr=0.0025로 자동 보정 |
| optimizer | auto | SGD 자동 선택 (CNN 계열) |
| lr0 / lrf | 0.01 / 0.01 | cosine 스케줄, 최종 lr≈0.0003 |
| warmup_epochs | 3 | lr 0.01→0.03→cosine 하강 |
| cache | ram | 데이터 전체 RAM 적재 |
| augmentation | mosaic=1.0, close_mosaic=10, erasing=0.4 | 마지막 10 epoch mosaic 해제 |
| loss weights | box=7.5, cls=0.5, dfl=1.5 | bbox 위치 정확도 우선 |
| seed | 42 | 재현 가능 |

**설정 파일:** [args.yaml](args.yaml)

---

## 2. 데이터셋 분석

`ai/runs/yolo/exp1_yolo26s_1280/labels.jpg`

### 클래스별 학습 인스턴스 수

| 클래스 | 인스턴스 수 | 상태 |
|---|---|---|
| can | 4,646 | ✅ |
| styrofoam | 4,149 | ✅ |
| bottle_cap | 4,157 | ✅ |
| plastic_bag | 3,502 | ✅ |
| paper | 3,366 | ✅ |
| plastic_container | 3,198 | ✅ |
| glass_bottle | 3,108 | ✅ |
| cigarette | 3,041 | ✅ |
| plastic_bottle | 3,037 | ✅ |
| **straw** | **417** | 🔴 심각한 불균형 |

> straw가 can 대비 1/11 수준. `--max-per-class 3000` cap에도 원천 데이터 부족으로 못 채운 것.

### bbox 분포 특징
- **중심 편향:** bbox 중심이 이미지 정중앙(x≈0.5, y≈0.5)에 집중 → AI Hub 스튜디오 촬영 특성
- **소형 클러스터:** width/height 0.02~0.05 범위의 작은 bbox 별도 존재 → **담배꽁초**
- **실제 환경과의 분포 차이(distribution shift):** 로봇 카메라에서는 물체가 가장자리에도 위치함

---

## 3. 학습 곡선

`ai/runs/yolo/exp1_yolo26s_1280/results.png`

### Loss 곡선 핵심 포인트

```
epoch 1~20:  빠른 하강 (주요 패턴 학습)
epoch 20~50: 완만한 하강
epoch 50~90: 거의 plateau → 데이터가 성능 병목임을 확인
epoch 91~100: close_mosaic 효과로 loss 급락
  - train/box_loss: 0.483 → 0.401
  - train/cls_loss: 0.271 → 0.208
```

### 과적합 여부
- **train loss와 val loss가 거의 같이 내려감** → 과적합 없음, 일반화 양호
- val/box_loss plateau (epoch 50 이후 0.391 → 0.383) → 데이터 품질이 병목

### 최종 성능 지표

| 지표 | 최종값 |
|---|---|
| Precision | 0.878 |
| Recall | 0.846 |
| mAP50 | 0.866 |
| mAP50-95 | 0.780 |
| gap (mAP50 - mAP50-95) | 0.086 ← 양호한 bbox 정밀도 |

### 학습률 스케줄
- warmup 3 epoch: lr 0.01 → 0.03 선형 증가
- epoch 4~100: cosine 하강 0.03 → 0.0003
- F1 최적 confidence threshold: **0.382** (현재 추론 설정은 conf=0.25)

---

## 4. 클래스별 성능

**[BoxPR_curve.png](BoxPR_curve.png) 기준 AP (mAP@0.5)**

| 클래스 | AP | 판정 |
|---|---|---|
| plastic_bottle | 0.973 | ✅ |
| styrofoam | 0.970 | ✅ |
| glass_bottle | 0.968 | ✅ |
| can | 0.964 | ✅ |
| plastic_container | 0.958 | ✅ |
| paper | 0.935 | ✅ |
| plastic_bag | 0.927 | ✅ |
| bottle_cap | 0.898 | ✅ |
| **cigarette** | **0.552** | 🔴 |
| **straw** | **0.514** | 🔴 |

---

## 5. Confusion Matrix

`ai/runs/yolo/exp1_yolo26s_1280/confusion_matrix_normalized.png`

### 주요 발견

**미탐지율 (background로 처리된 비율)**

| 클래스 | 미탐지율 | 원인 |
|---|---|---|
| cigarette | **50%** | 데이터 질 문제 (스튜디오 배경, 소형 bbox) |
| straw | **52%** | 데이터 수량 부족 (417장) |
| bottle_cap | 14% | 일부 미탐지 |
| 나머지 8개 | 1~8% | 정상 수준 |

**오탐율 (배경을 해당 클래스로 잘못 탐지)**
- cigarette: **19%** → 배경을 담배로 잘못 탐지하는 경우 많음
- plastic_bag: **19%** → 배경을 비닐봉지로 잘못 탐지

**클래스 간 혼동:** 0.01~0.03 수준으로 무시 가능

### 담배 문제의 이중성
```
① 실제 담배를 못 찾음 (recall 낮음) - 50% 미탐지
② 배경을 담배로 잘못 탐지 (precision 낮음) - 19% 오탐
→ 모델이 "담배가 어떻게 생겼는지" 패턴을 잘못 학습한 결과
→ 스튜디오 배경 + 소형 bbox 이미지를 걸러내야 함
```

---

## 6. PR / F1 Curve

| 파일 | 내용 |
|---|---|
| [BoxPR_curve.png](BoxPR_curve.png) | Precision-Recall 곡선 (면적 = AP) |
| [BoxF1_curve.png](BoxF1_curve.png) | F1-Confidence 곡선 |
| [BoxP_curve.png](BoxP_curve.png) | Precision-Confidence 곡선 |
| [BoxR_curve.png](BoxR_curve.png) | Recall-Confidence 곡선 |

### F1 Curve 핵심

`ai/runs/yolo/exp1_yolo26s_1280/BoxF1_curve.png`

- **최적 confidence threshold: 0.382** (all classes F1=0.86)
- 상위 8개 클래스: confidence 0.1~0.8 넓은 구간에서 F1 0.85~0.95 안정적 유지
- straw (하늘색): 어떤 threshold에서도 F1 0.60 미만 → threshold 조정으로 해결 불가

### Recall-Confidence 핵심

`ai/runs/yolo/exp1_yolo26s_1280/BoxR_curve.png`

```
cigarette, straw: conf=0.0에서도 recall이 0.50~0.60 수준
→ threshold를 아무리 낮춰도 절반은 못 찾음
→ 모델이 해당 클래스를 아예 background로 처리
→ 데이터 개선 없이는 해결 불가
```

---

## 7. 검증 이미지 예측 결과

labels(정답)와 pred(예측) 비교

| 구분 | labels (정답) | pred (예측) |
| --- | --- | --- |
| batch 0 | `ai/runs/yolo/exp1_yolo26s_1280/val_batch0_labels.jpg` | `ai/runs/yolo/exp1_yolo26s_1280/val_batch0_pred.jpg` |
| batch 1 | `ai/runs/yolo/exp1_yolo26s_1280/val_batch1_labels.jpg` | `ai/runs/yolo/exp1_yolo26s_1280/val_batch1_pred.jpg` |
| batch 2 | `ai/runs/yolo/exp1_yolo26s_1280/val_batch2_labels.jpg` | `ai/runs/yolo/exp1_yolo26s_1280/val_batch2_pred.jpg` |

### 관찰 사항
- 상위 8개 클래스: confidence 0.9~1.0으로 안정적 탐지, bbox 위치 정밀도 양호
- paper, plastic_bag: 형태에 따라 confidence 0.7~0.9로 약간 낮음
- cigarette, straw: val batch 전체에서 거의 탐지되지 않음 (confusion matrix 결과와 일치)
- **주의:** val 데이터는 train과 같은 AI Hub 분포 → 실제 로봇 환경에서는 성능 다를 수 있음

---

## 8. 결론 및 다음 액션

### 현재 모델 요약
```
✅ 8개 클래스 (can, bottle_cap, plastic_bag, paper, plastic_bottle,
               plastic_container, styrofoam, glass_bottle)
   → AP 0.90~0.97, 실용 수준 달성

🔴 cigarette: AP 0.552
   → 원인: 스튜디오 배경 + 소형 bbox 데이터 품질 문제
   → 해결: filter_cigarette.py 실행 후 재학습

🔴 straw: AP 0.514
   → 원인: 학습 데이터 417장 (다른 클래스의 1/10)
   → 해결: D435i로 직접 수집 후 재학습
```

### 우선순위별 액션 플랜

| 순위 | 작업 | 방법 |
|---|---|---|
| 1 | 담배 데이터 필터링 | `python ai/scripts/dataset/filter_cigarette.py --dry-run` 후 실제 실행 |
| 2 | 빨대 데이터 수집 | RealSense D435i로 실제 환경 촬영 |
| 3 | 재학습 | 동일 설정 또는 freeze=10 (backbone 고정) 옵션 검토 |
| 4 | 재분석 | 동일 파일들로 before/after 비교 |

### 추론 설정 참고

```bash
# 현재 설정 (recall 우선)
python ai/scripts/eval/realsense_infer.py --conf 0.25 --imgsz 640

# F1 최적 설정 (precision/recall 균형)
python ai/scripts/eval/realsense_infer.py --conf 0.382 --imgsz 640

# Jetson 배포 시 TensorRT 변환 필요
yolo export model=best.pt format=engine imgsz=640

# --imgsz 1280 도 30FPS 정도 나옴 (노트북 기준)
```

---

*분석일: 2026-05-06 | 분석자: 박주형*
