"""
data/processed/_staging/ → train / val / test 분할 (기본 80/10/10)

결과 구조 (YOLO 표준):
  data/processed/
  ├── images/
  │   ├── train/
  │   ├── val/
  │   └── test/
  └── labels/
      ├── train/
      ├── val/
      └── test/

- 고정 seed 로 재현 가능
- 기존 분할 산출물이 있으면 삭제 후 재생성 (idempotent)
- _staging/ 은 분할 후에도 유지 (비율 바꿔서 재분할하려면 필요)
"""

import argparse
import random
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PROCESSED = ROOT / "data" / "processed"
STAGE_IMG = PROCESSED / "_staging" / "images"
STAGE_LBL = PROCESSED / "_staging" / "labels"

SPLITS = ("train", "val", "test")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--train", type=float, default=0.8)
    parser.add_argument("--val",   type=float, default=0.1)
    parser.add_argument("--test",  type=float, default=0.1)
    parser.add_argument("--seed",  type=int,   default=42)
    args = parser.parse_args()

    ratios = (args.train, args.val, args.test)
    if abs(sum(ratios) - 1.0) > 1e-6:
        raise SystemExit(f"비율 합이 1.0 이 아님: {ratios}")

    if not STAGE_IMG.exists():
        raise SystemExit(f"_staging 이 없습니다: {STAGE_IMG}\n먼저 taco_to_yolo.py 를 실행하세요.")

    # 라벨이 있는 이미지만 분할 대상
    images = sorted(STAGE_IMG.glob("*.[jJ][pP][gG]"))
    pairs: list[tuple[Path, Path]] = []
    for img in images:
        lbl = STAGE_LBL / (img.stem + ".txt")
        if lbl.exists():
            pairs.append((img, lbl))

    if not pairs:
        raise SystemExit("분할할 이미지-라벨 쌍이 없습니다.")

    rng = random.Random(args.seed)
    rng.shuffle(pairs)

    n = len(pairs)
    n_train = int(n * args.train)
    n_val = int(n * args.val)
    split_map = {
        "train": pairs[:n_train],
        "val":   pairs[n_train:n_train + n_val],
        "test":  pairs[n_train + n_val:],
    }

    # 기존 분할 제거
    for split in SPLITS:
        for sub in ("images", "labels"):
            d = PROCESSED / sub / split
            if d.exists():
                shutil.rmtree(d)
            d.mkdir(parents=True)

    # 복사
    for split, items in split_map.items():
        img_out = PROCESSED / "images" / split
        lbl_out = PROCESSED / "labels" / split
        for img, lbl in items:
            shutil.copy2(img, img_out / img.name)
            shutil.copy2(lbl, lbl_out / lbl.name)
        print(f"{split:5s}: {len(items):5d} 장")

    print(f"\n총 {n}장 분할 완료 → {PROCESSED}")
    print(f"다음 단계: ai/configs/dataset/taco.yaml 로 ultralytics 학습 시작")


if __name__ == "__main__":
    main()
