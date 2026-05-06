"""
Roboflow 다중 데이터셋 → YOLO 변환 + gray mask

입력:  ai/data/raw/roboflow/{dataset}/data.yaml
       ai/data/raw/roboflow/{dataset}/{train,valid,test}/{images,labels}/
출력:  ai/data/processed/_staging/roboflow/images/{cls}_{dataset}_{stem}.jpg
       ai/data/processed/_staging/roboflow/labels/{cls}_{dataset}_{stem}.txt

처리 로직:
  각 bbox에 대해:
    우리 클래스 매핑 O → 라벨 유지 (우리 ID로 변환)
    우리 클래스 매핑 X → bbox 영역을 회색(128,128,128)으로 마스킹
  매핑 라벨 ≥ 1개인 이미지만 출력. 0개이면 SKIP.

9 (+1 pending) 클래스:
  0 cigarette   1 bottle_cap   2 plastic_bag   3 paper
  4 plastic_bottle   5 can   6 plastic_container
  7 styrofoam   8 glass_bottle
  9 straw — 수량 확인 후 확정 예정
"""

import argparse
import shutil
from collections import Counter
from pathlib import Path

import yaml
from PIL import Image, ImageDraw
from tqdm import tqdm

ROOT = Path(__file__).resolve().parents[3]
RAW_ROOT = ROOT / "data" / "raw" / "roboflow"
DST_IMG = ROOT / "data" / "processed" / "_staging" / "roboflow" / "images"
DST_LBL = ROOT / "data" / "processed" / "_staging" / "roboflow" / "labels"

SPLITS = ("train", "valid", "test")
IMG_EXTS = {".jpg", ".jpeg", ".png"}
GRAY = (128, 128, 128)

CLASS_NAMES = [
    "cigarette",         # 0
    "bottle_cap",        # 1
    "plastic_bag",       # 2
    "paper",             # 3
    "plastic_bottle",    # 4
    "can",               # 5
    "plastic_container", # 6
    "styrofoam",         # 7
    "glass_bottle",      # 8
    "straw",             # 9 (수량 확인 후 확정)
]

# 데이터셋별 Roboflow 클래스명 → 우리 클래스 ID
# 등록 안 된 클래스는 gray mask 처리
DATASET_MAP: dict[str, dict[str, int]] = {
    "taco_22cls": {
        "Cigarette":       0,
        "Bottle cap":      1,
        "Metal cap":       1,   # 금속 병뚜껑
        "Plastic bag":     2,
        "Wrapper":         2,   # 과자봉지/포장지류
        "Paper":           3,
        "Carton":          3,   # 골판지/카톤박스
        "Can":             5,
        "Plastic vessels": 6,
        "Styrofoam cup":   7,
        "Styrofoam piece": 7,
        "Glass bottle":    8,
        "Straw":           9,   # 수량 확인 후 포함 여부 결정
        # gray mask: Aluminium foil, Bottle, Lid, Metal, Other litter,
        #            Other plastic, Plastic buoy, Pop tab, Styrofoam_Buoy
    },
    "cigarette_butts_1130": {
        "Cigarrette-butt": 0,   # 원본 오타 그대로
        "0":               0,   # 클래스명이 숫자 문자열 — 실제론 담배 꽁초
        "snus":            0,   # 납작해진 담배 꽁초류
    },
    "bottle_cap_1": {
        # 브랜드/색상 분류 데이터셋 — 전 클래스가 병뚜껑이므로 모두 1번 매핑
        "Back":       1,
        "Front":      1,
        "Pepsi":      1,
        "Sprite":     1,
        "TamSaaSoo":  1,
        "biru":       1,
        "biru muda":  1,
        "cider":      1,
        "cocacola":   1,
    },
    "bottle_cap_2": {
        "bottle-cap": 1,
    },
    "cigarette_butts_2036": {
        "CigaretteButt": 0,
    },
    "cigarette_butts_2361": {
        "Cigarette_butt": 0,
    },
}


def yolo_to_pixel(
    cx: float, cy: float, bw: float, bh: float, W: int, H: int
) -> tuple[int, int, int, int]:
    x1 = max(0, int((cx - bw / 2) * W))
    y1 = max(0, int((cy - bh / 2) * H))
    x2 = min(W, int((cx + bw / 2) * W))
    y2 = min(H, int((cy + bh / 2) * H))
    return x1, y1, x2, y2


def process_image(
    img_path: Path,
    lbl_path: Path,
    name_to_our: dict[str, int],
    names: list[str],
    dataset: str,
    dry_run: bool,
) -> tuple[int, int, list[int]]:
    """
    Returns:
      (1, 0, [our_cls_ids])  — 출력 성공
      (0, 1, [])             — SKIP
    """
    try:
        raw_lines = lbl_path.read_text(encoding="utf-8").splitlines()
    except (OSError, UnicodeDecodeError):
        return 0, 1, []

    mapped_lines: list[str] = []      # 출력할 YOLO 라인
    mapped_cls: list[int] = []        # 출력 클래스 ID
    mask_coords: list[tuple] = []     # 마스킹할 normalized bbox

    for line in raw_lines:
        line = line.strip()
        if not line:
            continue
        parts = line.split()
        if len(parts) < 5:
            continue
        try:
            cls_id = int(parts[0])
            cx, cy, bw, bh = map(float, parts[1:5])
        except ValueError:
            continue
        if cls_id >= len(names):
            continue

        our_cls = name_to_our.get(names[cls_id])
        if our_cls is not None:
            mapped_lines.append(f"{our_cls} {cx:.6f} {cy:.6f} {bw:.6f} {bh:.6f}")
            mapped_cls.append(our_cls)
        else:
            mask_coords.append((cx, cy, bw, bh))

    if not mapped_lines:
        return 0, 1, []

    if not dry_run:
        primary = CLASS_NAMES[mapped_cls[0]] if mapped_cls[0] < len(CLASS_NAMES) else f"cls{mapped_cls[0]}"
        ext = img_path.suffix.lower()
        if ext == ".jpeg":
            ext = ".jpg"
        out_stem = f"{primary}__{dataset}__{img_path.stem}"
        out_img = DST_IMG / f"{out_stem}{ext}"
        out_lbl = DST_LBL / f"{out_stem}.txt"

        if mask_coords:
            img = Image.open(img_path).convert("RGB")
            W, H = img.size
            draw = ImageDraw.Draw(img)
            for cx, cy, bw, bh in mask_coords:
                draw.rectangle(yolo_to_pixel(cx, cy, bw, bh, W, H), fill=GRAY)
            img.save(out_img)
        else:
            shutil.copy2(img_path, out_img)

        out_lbl.write_text("\n".join(mapped_lines) + "\n", encoding="utf-8")

    return 1, 0, mapped_cls


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--dry-run", action="store_true",
                        help="실제 파일 복사 없이 통계만 출력")
    parser.add_argument("--datasets", nargs="+", metavar="NAME",
                        help="처리할 데이터셋 폴더명 지정 (기본: 전체). 예) --datasets cigarette_butts_2036 cigarette_butts_2361")
    args = parser.parse_args()

    if not RAW_ROOT.exists():
        raise SystemExit(f"Roboflow raw 없음: {RAW_ROOT}")

    if not args.dry_run:
        DST_IMG.mkdir(parents=True, exist_ok=True)
        DST_LBL.mkdir(parents=True, exist_ok=True)

    print(f"raw 루트: {RAW_ROOT}")
    if args.datasets:
        print(f"대상 데이터셋: {args.datasets}")
    if args.dry_run:
        print("모드:    DRY-RUN\n")
    else:
        print()

    total_written = 0
    total_skipped = 0
    by_class_bbox: Counter[int] = Counter()      # 전체 bbox 수
    by_class_img: Counter[int] = Counter()       # primary 클래스 기준 이미지 수

    for dataset_dir in sorted(RAW_ROOT.iterdir()):
        if not dataset_dir.is_dir():
            continue
        dataset = dataset_dir.name
        if args.datasets and dataset not in args.datasets:
            continue
        yaml_path = dataset_dir / "data.yaml"
        if not yaml_path.exists():
            continue

        name_to_our = DATASET_MAP.get(dataset)
        if name_to_our is None:
            print(f"[{dataset}] SKIP — DATASET_MAP에 없음\n")
            continue

        with open(yaml_path, "r", encoding="utf-8") as f:
            data = yaml.safe_load(f)
        names: list[str] = data["names"]

        unmapped = [n for n in names if n not in name_to_our]
        print(f"[{dataset}]  원본 {len(names)}클래스 / 매핑 {len(name_to_our)}개 / gray mask {len(unmapped)}개")
        print(f"  gray mask: {unmapped}")

        ds_written = ds_skipped = 0

        for split in SPLITS:
            img_dir = dataset_dir / split / "images"
            lbl_dir = dataset_dir / split / "labels"
            if not img_dir.exists():
                continue
            imgs = sorted(p for p in img_dir.iterdir() if p.suffix.lower() in IMG_EXTS)
            for img_path in tqdm(imgs, desc=f"  {split}"):
                lbl_path = lbl_dir / (img_path.stem + ".txt")
                if not lbl_path.exists():
                    ds_skipped += 1
                    continue
                w, sk, cls_ids = process_image(
                    img_path, lbl_path, name_to_our, names, dataset, args.dry_run
                )
                ds_written += w
                ds_skipped += sk
                if w:
                    for c in cls_ids:
                        by_class_bbox[c] += 1
                    by_class_img[cls_ids[0]] += 1

        print(f"  → 출력 {ds_written:,} / 스킵 {ds_skipped:,}\n")
        total_written += ds_written
        total_skipped += ds_skipped

    # ── 결과 출력 ──────────────────────────────────────────────────────────────
    print("=" * 65)
    print("변환 결과")
    print("=" * 65)
    print(f"  총 출력:  {total_written:,}")
    print(f"  총 스킵:  {total_skipped:,}")
    print()
    print("클래스별 분포:")
    print(f"  {'클래스':<22} {'이미지(primary)':>16}  {'bbox':>8}")
    print("-" * 65)
    for cls_id in sorted(by_class_bbox):
        name = CLASS_NAMES[cls_id] if cls_id < len(CLASS_NAMES) else f"cls{cls_id}"
        suffix = "  ← 수량 확인 후 확정" if name == "straw" else ""
        print(f"  {cls_id}  {name:<20} {by_class_img[cls_id]:>16,}  {by_class_bbox[cls_id]:>8,}{suffix}")

    if args.dry_run:
        print("\nDRY-RUN — 실제 파일 변경 안 됨")
    else:
        print(f"\n출력: {DST_IMG.parent}")
        print("다음 단계: cleanup_orphan_labels.py roboflow → deduplicate.py → split_dataset.py")


if __name__ == "__main__":
    main()
