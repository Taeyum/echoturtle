"""
TACO (COCO 포맷) → YOLO 포맷 변환

입력:  data/raw/taco/annotations.json + data/raw/taco/data/batch_N/*.jpg
출력:  data/processed/_staging/images/*.jpg
       data/processed/_staging/labels/*.txt

이후 split_dataset.py 가 _staging/ → images|labels/{train,val,test}/ 로 분할.

TACO 60개 카테고리를 supercategory(28개) 단위로 집계한 뒤, 프로젝트 8 클래스에
매핑되는 것만 남기고 나머지 어노테이션은 스킵. 매핑에서 제외된 supercategory는
Phase 2(회피) 대상 또는 잡음으로 취급.
"""

import json
import shutil
from pathlib import Path
from tqdm import tqdm

ROOT = Path(__file__).resolve().parents[2]
SRC_ANNO = ROOT / "data" / "raw" / "taco" / "annotations.json"
SRC_IMG = ROOT / "data" / "raw" / "taco" / "data"
DST_IMG = ROOT / "data" / "processed" / "_staging" / "images"
DST_LBL = ROOT / "data" / "processed" / "_staging" / "labels"

# TACO supercategory → 프로젝트 클래스 ID (8클래스)
SUPERCATEGORY_TO_CLASS: dict[str, int] = {
    "Cigarette":             0,  # 담배
    "Bottle cap":            1,  # 병뚜껑
    "Plastic bag & wrapper": 2,  # 비닐봉투 및 포장지
    "Paper":                 3,  # 종이
    "Bottle":                4,  # 병
    "Can":                   5,  # 캔
    "Cup":                   6,  # 컵
    "Plastic container":     7,  # 플라스틱 용기
}

CLASS_NAMES = [
    "cigarette",
    "bottle_cap",
    "plastic_bag_wrapper",
    "paper",
    "bottle",
    "can",
    "cup",
    "plastic_container",
]


def main() -> None:
    if not SRC_ANNO.exists():
        raise SystemExit(f"annotations.json 이 없습니다: {SRC_ANNO}\n먼저 download_taco.py 를 실행하세요.")

    with open(SRC_ANNO, "r", encoding="utf-8") as f:
        coco = json.load(f)

    # TACO category_id → 프로젝트 class_id
    cat_to_cls: dict[int, int] = {}
    mapped_supers: set[str] = set()
    for cat in coco["categories"]:
        cls = SUPERCATEGORY_TO_CLASS.get(cat["supercategory"])
        if cls is not None:
            cat_to_cls[cat["id"]] = cls
            mapped_supers.add(cat["supercategory"])

    all_supers = {c["supercategory"] for c in coco["categories"]}
    print(f"TACO supercategory {len(all_supers)}개 중 {len(mapped_supers)}개 매핑")
    print(f"  매핑됨:    {sorted(mapped_supers)}")
    print(f"  제외됨:    {sorted(all_supers - mapped_supers)}\n")

    img_by_id = {img["id"]: img for img in coco["images"]}

    # image_id → [YOLO 라벨 라인]
    labels_by_img: dict[int, list[str]] = {}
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

        labels_by_img.setdefault(anno["image_id"], []).append(
            f"{cls} {cx:.6f} {cy:.6f} {nw:.6f} {nh:.6f}"
        )

    DST_IMG.mkdir(parents=True, exist_ok=True)
    DST_LBL.mkdir(parents=True, exist_ok=True)

    written = 0
    missing = 0
    for img_id, lines in tqdm(labels_by_img.items(), desc="변환"):
        img = img_by_id[img_id]
        src = SRC_IMG / img["file_name"]
        if not src.exists():
            missing += 1
            continue

        # batch_1/000000.jpg → batch_1_000000.jpg (flat name)
        flat = img["file_name"].replace("/", "_").replace("\\", "_")
        dst_img = DST_IMG / flat
        dst_lbl = DST_LBL / (Path(flat).stem + ".txt")

        if not dst_img.exists():
            shutil.copy2(src, dst_img)
        dst_lbl.write_text("\n".join(lines) + "\n", encoding="utf-8")
        written += 1

    print(f"\n변환 완료: {written}장")
    print(f"  매핑 제외 어노테이션: {skipped}개")
    print(f"  원본 이미지 없음:     {missing}장")
    print(f"\n출력: {DST_IMG.parent}")
    print(f"다음 단계: python ai/scripts/dataset/split_dataset.py")


if __name__ == "__main__":
    main()
