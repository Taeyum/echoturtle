"""
YOLO 학습 스크립트 — 데이터 exp2 (9클래스, 담배 데이터 정제, straw 제외)

데이터 변경점 (vs train.py / d1):
  - cigarette: 추가 roboflow 데이터셋 2개 (cigarette_butts_2036, 2361)
  - cigarette: 저품질 필터링 (dark / small bbox / studio 배경)
  - taco_22cls cigarette 전량 제거
  - straw 제외 → 9클래스 (학습 데이터 부족, 추후 수집 후 재실험)
  - manifest: _manifests/exp2/

실험 계획 (모델/해상도 변수 — 데이터 d1 과 동일 구조로 비교):
  d2_exp1: yolo26s / imgsz=1280  ← d1_exp1 과 직접 비교
  d2_exp2: yolo26m / imgsz=1280
  d2_exp3: yolo26s / imgsz=1280 + copy_paste
  d2_exp4: yolo26m / imgsz=1280 + copy_paste

실행:
  mkdir -p ~/turtle/logs
  nohup python train_exp2.py --exp 1 > ~/turtle/logs/d2_exp1.log 2>&1 &

  # 로그 실시간 확인
  tail -f ~/turtle/logs/d2_exp1.log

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

settings.update({"wandb": True})


def _build_data_yaml() -> str:
    """unified_9cls.yaml 의 path 를 절대경로로 오버라이드한 런타임 yaml 경로 반환."""
    src = _AI_ROOT / "configs" / "dataset" / "unified_9cls.yaml"
    cfg = yaml.safe_load(src.read_text(encoding="utf-8"))
    cfg["path"] = str(_AI_ROOT / "data" / "processed")
    out = _AI_ROOT / "runs" / ".data_exp2.yaml"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(yaml.dump(cfg, allow_unicode=True), encoding="utf-8")
    return str(out)


DATA = _build_data_yaml()
PROJECT = str(_AI_ROOT / "runs")
WANDB_PROJECT = "turtle-yolo"
SEED = 42

EXPERIMENTS = {
    1: dict(model="yolo26s.pt", imgsz=1280, batch=16, epochs=100, patience=30,
            copy_paste=0.0, name="d2_exp1_yolo26s_1280"),
    2: dict(model="yolo26m.pt", imgsz=1280, batch=12, epochs=100, patience=30,
            copy_paste=0.0, name="d2_exp2_yolo26m_1280"),
    3: dict(model="yolo26s.pt", imgsz=1280, batch=16, epochs=100, patience=30,
            copy_paste=0.2, name="d2_exp3_yolo26s_1280_cp"),
    4: dict(model="yolo26m.pt", imgsz=1280, batch=12, epochs=100, patience=30,
            copy_paste=0.2, name="d2_exp4_yolo26m_1280_cp"),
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
                        help="W&B 로깅 비활성화 (디버깅용)")
    args = parser.parse_args()

    cfg = EXPERIMENTS[args.exp]
    epochs = args.epochs if args.epochs is not None else cfg["epochs"]
    patience = args.patience if args.patience is not None else cfg["patience"]
    print(f"=== 데이터 exp2 / 실험 {args.exp}: {cfg['name']} | imgsz={cfg['imgsz']} | batch={cfg['batch']} "
          f"| epochs={epochs} | patience={patience} ===")

    if not args.no_wandb:
        wandb.init(
            project=WANDB_PROJECT,
            name=cfg["name"],
            config={**cfg, "epochs": epochs, "patience": patience, "seed": SEED,
                    "data": "exp2_9cls"},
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

        seed=SEED,
        optimizer="auto",
        cos_lr=True,
        patience=patience,
        amp=True,

        copy_paste=cfg["copy_paste"],

        workers=8,
        cache="ram",

        val=True,
        save_period=10,
        plots=True,
        verbose=True,
    )

    if not args.no_wandb:
        wandb.finish()


if __name__ == "__main__":
    main()
