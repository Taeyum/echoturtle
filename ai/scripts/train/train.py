"""
YOLO 학습 스크립트

실험 계획:
  exp1: yolo26s / imgsz=640  ← baseline. cigarette/straw mAP 확인용
  exp2: yolo26m / imgsz=640  ← 모델 크기 효과
  exp3: yolo26s / imgsz=1280 ← 해상도 효과 (작은 물체 핵심)
  exp4: yolo26m / imgsz=1280 ← 둘 다 올렸을 때 상한선

baseline 은 augmentation 추가 없이 기본값으로 학습.
이후 실험(copy_paste 등)에서 효과 분리해서 비교.

실행:
  mkdir -p ~/turtle/logs
  nohup python train.py --exp 1 > ~/turtle/logs/exp1.log 2>&1 &

  # 로그 실시간 확인
  tail -f ~/turtle/logs/exp1.log

  # 실행 중인 프로세스 확인
  ps -ef | grep k14c205
"""

import argparse
import os
from pathlib import Path

import yaml

_AI_ROOT = Path(__file__).resolve().parents[2]  # ai/

# GPU 지정 (Device 3 고정)
os.environ["CUDA_DEVICE_ORDER"] = "PCI_BUS_ID"
os.environ["CUDA_VISIBLE_DEVICES"] = "3"

import wandb  # noqa: E402
from ultralytics import YOLO, settings  # noqa: E402

# Ultralytics 의 W&B 자동 로깅 활성화 (기본값 False).
# 이 설정 없이 wandb.init() 만 호출하면 System 메트릭만 잡히고
# train/val 메트릭은 W&B 에 올라가지 않음.
settings.update({"wandb": True})


def _build_data_yaml() -> str:
    """unified_10cls.yaml 의 path 를 절대경로로 오버라이드한 런타임 yaml 경로 반환.

    Ultralytics 는 yaml 의 상대경로 path 를 자체 datasets_dir 기준으로 해석해서
    실행 환경에 따라 경로가 달라지는 문제가 있음. 절대경로로 고정해 우회.
    """
    src = _AI_ROOT / "configs" / "dataset" / "unified_10cls.yaml"
    cfg = yaml.safe_load(src.read_text(encoding="utf-8"))
    cfg["path"] = str(_AI_ROOT / "data" / "processed")
    out = _AI_ROOT / "runs" / ".data.yaml"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(yaml.dump(cfg, allow_unicode=True), encoding="utf-8")
    return str(out)


DATA = _build_data_yaml()
PROJECT = str(_AI_ROOT / "runs")
WANDB_PROJECT = "turtle-yolo"
SEED = 42

EXPERIMENTS = {
    1: dict(model="yolo26s.pt", imgsz=1280, batch=16, epochs=100, patience=30,
            copy_paste=0.0, name="exp1_yolo26s_1280"),
    2: dict(model="yolo26m.pt", imgsz=1280, batch=12, epochs=100, patience=30,
            copy_paste=0.0, name="exp2_yolo26m_1280"),
    3: dict(model="yolo26s.pt", imgsz=1280, batch=16, epochs=100, patience=30,
            copy_paste=0.2, name="exp3_yolo26s_1280_cp"),
    4: dict(model="yolo26m.pt", imgsz=1280, batch=12, epochs=100, patience=30,
            copy_paste=0.2, name="exp4_yolo26m_1280_cp"),
}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--exp", type=int, required=True, choices=[1, 2, 3, 4],
                        help="실험 번호 (1~4)")
    parser.add_argument("--epochs", type=int, default=None,
                        help="EXPERIMENTS의 epochs 오버라이드 (디버깅용)")
    parser.add_argument("--patience", type=int, default=None,
                        help="EXPERIMENTS의 patience 오버라이드 (디버깅용)")
    parser.add_argument("--no-wandb", action="store_true",
                        help="W&B 로깅 비활성화 (디버깅 용)")
    args = parser.parse_args()

    cfg = EXPERIMENTS[args.exp]
    epochs = args.epochs if args.epochs is not None else cfg["epochs"]
    patience = args.patience if args.patience is not None else cfg["patience"]
    print(f"=== 실험 {args.exp}: {cfg['name']} | imgsz={cfg['imgsz']} | batch={cfg['batch']} "
          f"| epochs={epochs} | patience={patience} ===")

    # W&B 초기화 (Ultralytics 가 active run 감지하면 자동 metric 로깅)
    if not args.no_wandb:
        wandb.init(
            project=WANDB_PROJECT,
            name=cfg["name"],
            config={**cfg, "epochs": epochs, "patience": patience, "seed": SEED},
        )

    model = YOLO(cfg["model"])
    model.train(
        data=DATA,
        epochs=epochs,
        imgsz=cfg["imgsz"],
        batch=cfg["batch"],
        project=PROJECT,
        name=cfg["name"],
        exist_ok=False,

        # 학습 안정성
        seed=SEED,
        optimizer="auto",       # 데이터셋 크기/모델에 따라 SGD/AdamW 자동 선택
        cos_lr=True,            # cosine LR scheduler
        patience=patience,      # early stopping
        amp=True,               # mixed precision

        # Augmentation
        copy_paste=cfg["copy_paste"],  # cigarette/straw 같은 소수 클래스 보강용

        # 성능
        workers=8,              # DataLoader 워커
        cache="ram",            # 47k 이미지 RAM 캐싱 (학습 2~3배 빠름)

        # 검증/저장
        val=True,
        save_period=10,         # 10에폭마다 체크포인트
        plots=True,             # validation plot 자동 생성
        verbose=True,
    )

    if not args.no_wandb:
        wandb.finish()


if __name__ == "__main__":
    main()
