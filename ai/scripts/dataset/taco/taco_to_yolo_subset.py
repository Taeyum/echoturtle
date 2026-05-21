"""
TACO (COCO 포맷) → YOLO subset 변환 (cigarette / bottle_cap / straw 만)

기존 taco_to_yolo.py 는 8클래스 baseline 학습용 (전체 supercategory 변환).
이 스크립트는 통합 10클래스 데이터셋의 부족한 클래스 보강용 — 다음 3개만 추출:

  TACO category name             → 우리 10클래스
  ─────────────────────────────────────────────────
  "Cigarette"                    → cigarette  (0)
  "Plastic bottle cap"           → bottle_cap (1)
  "Metal bottle cap"             → bottle_cap (1)
  "Plastic straw"                → straw      (9)
  "Paper straw"                  → straw      (9)

입력:  ai/data/raw/taco/annotations.json + ai/data/raw/taco/data/batch_N/*.jpg
출력:  ai/data/processed/_staging/taco/images/{cls}_taco_batch_N_M.jpg
       ai/data/processed/_staging/taco/labels/{cls}_taco_batch_N_M.txt

이후 split_dataset.py 가 _staging/{aihub,roboflow,taco}/ 통합해서 분할.
중복 가능성: TACO 1500 ↔ Roboflow TACO 기반 데이터셋은 deduplicate.py 로 제거.
"""

import json
import shutil
from collections import Counter, defaultdict
from pathlib import Path
from tqdm import tqdm

ROOT = Path(__file__).resolve().parents[3]
SRC_ANNO = ROOT / "data" / "raw" / "taco" / "annotations.json"
SRC_IMG = ROOT / "data" / "raw" / "taco" / "data"
DST_IMG = ROOT / "data" / "processed" / "_staging" / "taco" / "images"
DST_LBL = ROOT / "data" / "processed" / "_staging" / "taco" / "labels"

# TACO name (specific category) → 우리 10클래스 ID
TACO_NAME_TO_CLASS: dict[str, int] = {
    "Cigarette":          0,  # cigarette
    "Plastic bottle cap": 1,  # bottle_cap
    "Metal bottle cap":   1,  # bottle_cap
    "Plastic straw":      9,  # straw
    "Paper straw":        9,  # straw
}

CLASS_NAMES = {
    0: "cigarette",
    1: "bottle_cap",
    9: "straw",
}


def main() -> None:
    if not SRC_ANNO.exists():
        raise SystemExit(f"annotations.json 이 없습니다: {SRC_ANNO}")

    with open(SRC_ANNO, "r", encoding="utf-8") as f:
        coco = json.load(f)

    # TACO category_id → 우리 클래스 ID
    cat_to_cls: dict[int, int] = {}
    matched_names: set[str] = set()
    for cat in coco["categories"]:
        cls = TACO_NAME_TO_CLASS.get(cat["name"])
        if cls is not None:
            cat_to_cls[cat["id"]] = cls
            matched_names.add(cat["name"])

    expected = set(TACO_NAME_TO_CLASS.keys())
    missing = expected - matched_names
    print(f"TACO 카테고리 매핑")
    print(f"  매칭 성공: {sorted(matched_names)}")
    if missing:
        print(f"  ⚠ 매칭 실패 (annotations.json 에 없는 이름): {sorted(missing)}")
    print()

    img_by_id = {img["id"]: img for img in coco["images"]}

    # image_id → [(cls, yolo_line)]
    labels_by_img: dict[int, list[tuple[int, str]]] = defaultdict(list)
    skipped = 0
    for anno in coco["annotations"]:
        cls = cat_to_cls.get(anno["category_id"])
        if cls is None:
            skipped += 1
            continue

        img = img_by_id[anno["image_id"]]
        w, h = img["width"], img["height"]
        x, y, bw, bh = anno["bbox"]  # COCO: [x_min, y_min, w, h]

        cx = (x + bw / 2) / w
        cy = (y + bh / 2) / h
        nw = bw / w
        nh = bh / h

        if nw <= 0 or nh <= 0:
            continue

        cx = max(0.0, min(1.0, cx))
        cy = max(0.0, min(1.0, cy))
        nw = max(0.0, min(1.0, nw))
        nh = max(0.0, min(1.0, nh))

        labels_by_img[anno["image_id"]].append(
            (cls, f"{cls} {cx:.6f} {cy:.6f} {nw:.6f} {nh:.6f}")
        )

    DST_IMG.mkdir(parents=True, exist_ok=True)
    DST_LBL.mkdir(parents=True, exist_ok=True)

    by_class = Counter()
    by_class_unique_imgs = defaultdict(set)
    written = 0
    missing_imgs = 0
    for img_id, items in tqdm(labels_by_img.items(), desc="변환"):
        img = img_by_id[img_id]
        src = SRC_IMG / img["file_name"]
        if not src.exists():
            missing_imgs += 1
            continue

        # batch_1/000000.jpg → batch_1_000000
        flat = img["file_name"].replace("/", "_").replace("\\", "_")
        flat_stem = Path(flat).stem
        ext = Path(flat).suffix.lower()
        if ext == ".jpeg":
            ext = ".jpg"

        # 첫 라벨의 클래스를 prefix 로 사용 (검색 편의)
        primary_cls = items[0][0]
        prefix = CLASS_NAMES[primary_cls]
        out_stem = f"{prefix}_taco_{flat_stem}"

        dst_img = DST_IMG / f"{out_stem}{ext}"
        dst_lbl = DST_LBL / f"{out_stem}.txt"

        if not dst_img.exists():
            shutil.copy2(src, dst_img)
        dst_lbl.write_text("\n".join(line for _, line in items) + "\n", encoding="utf-8")

        for cls, _ in items:
            by_class[cls] += 1
            by_class_unique_imgs[cls].add(img_id)
        written += 1

    # ── 결과 출력 ──────────────────────────────────────────────────────────────
    print("\n" + "=" * 60)
    print("변환 결과")
    print("=" * 60)
    print(f"  처리 이미지:               {written:,}")
    print(f"  매핑 제외 어노테이션:      {skipped:,}")
    print(f"  원본 이미지 누락:          {missing_imgs:,}")
    print()
    print("클래스별 분포:")
    print("-" * 60)
    for cls in sorted(by_class):
        name = CLASS_NAMES[cls]
        bbox_cnt = by_class[cls]
        img_cnt = len(by_class_unique_imgs[cls])
        print(f"  {cls}  {name:<12}  bbox {bbox_cnt:>5,}  /  unique img {img_cnt:>4,}")

    print(f"\n출력: {DST_IMG.parent}")
    print("다음 단계: roboflow_to_yolo.py → deduplicate.py → split_dataset.py")


if __name__ == "__main__":
    main()
