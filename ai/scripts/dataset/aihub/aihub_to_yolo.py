"""
AI Hub 생활폐기물 이미지 (Dataset B) → YOLO 포맷 변환

입력 (Training + Validation 모두 합쳐서 처리, split은 split_dataset.py 가 새로 함):
  data/raw/aihub/Trash/Training/
    ├── Training_라벨링데이터/{대분류}/{소분류}/{세션ID}/{세션ID}_N.Json
    └── [T원천]{대분류}_{소분류}_{소분류}/{세션ID}/{세션ID}_N.jpg
  data/raw/aihub/Trash/Validation/
    ├── [V라벨링]라벨링데이터/{대분류}/{소분류}/{세션ID}/{세션ID}_N.Json
    └── [V원천]{대분류}_{소분류}_{소분류}/{세션ID}/{세션ID}_N.jpg

출력 (split 전 staging, 소스별 분리):
  data/processed/_staging/aihub/images/{our_class}_{소분류_en}_{세션ID}_{N}.jpg
  data/processed/_staging/aihub/labels/{our_class}_{소분류_en}_{세션ID}_{N}.txt

이후 split_dataset.py 가 _staging/{aihub,roboflow}/ → images|labels/{train,val,test}/ 로 분할.

10 클래스 매핑:
  비닐         → plastic_bag (2)
  종이류       → paper (3)                  [소분류 무관 전체 통합]
  페트병       → plastic_bottle (4) / plastic_container (6)  [일회용음료수잔 → plastic_container]
  캔류         → can (5)
  플라스틱류   → plastic_container (6)      [컵·용기 통합]
  스티로폼     → styrofoam (7)
  유리병       → glass_bottle (8)
  나머지(가구류/고철류/나무/도기류/의류/자전거/전자제품/형광등) → 전체 SKIP

  * cigarette(0), bottle_cap(1), straw(9) 는 Roboflow 에서 채움
  * SKIP_DETAILS 에 정의된 소분류는 학습에서 제외 (실외 부적합 / 데이터 부족 / 모호)
"""

import argparse
import json
import re
import shutil
from pathlib import Path
from tqdm import tqdm

ROOT = Path(__file__).resolve().parents[3]
TRASH_ROOT = ROOT / "data" / "raw" / "aihub" / "Trash"
DST_IMG = ROOT / "data" / "processed" / "_staging" / "aihub" / "images"
DST_LBL = ROOT / "data" / "processed" / "_staging" / "aihub" / "labels"

# AI Hub 원본 split 별 (라벨 폴더, 원천 prefix)
SPLIT_DIRS = [
    ("Training",   "Training_라벨링데이터", "[T원천]"),
    ("Validation", "[V라벨링]라벨링데이터", "[V원천]"),
]

# 10 클래스 (final unified scheme — plastic_cup + plastic_container 통합)
CLASS_NAMES = [
    "cigarette",          # 0  ← Roboflow
    "bottle_cap",         # 1  ← Roboflow
    "plastic_bag",        # 2  ← Dataset B (비닐)
    "paper",              # 3  ← Dataset B (종이류 전체, 소분류는 파일명으로 구분)
    "plastic_bottle",     # 4  ← Dataset B (페트병 → 페트병)
    "can",                # 5  ← Dataset B (캔류)
    "plastic_container",  # 6  ← Dataset B (플라스틱류 + 페트병/일회용음료수잔)
    "styrofoam",          # 7  ← Dataset B (스티로폼)
    "glass_bottle",       # 8  ← Dataset B (유리병)
    "straw",              # 9  ← Roboflow
]
CLASS_ID = {name: i for i, name in enumerate(CLASS_NAMES)}

# 카테고리/소분류별 SKIP
SKIP_DETAILS: dict[str, set[str]] = {
    "비닐":       {"리필용기", "일회용덮개", "기타"},          # 실내 아이템 or 데이터 부족
    "종이류":     {"기타", "신문지", "책자", "노트", "신발상자"},  # 모호 / 실외 드묾 / 데이터 부족
    "페트병":     {"기타"},
    "캔류":       {"참기름캔", "스팸류"},                      # 주방 아이템
    "유리병":     {"주방용기", "물병", "기타"},
    "스티로폼":   {"보호재"},
    "플라스틱류": {"바구니", "장남감"},                        # "장남감"은 원본 폴더 오타 (AI Hub 원본 그대로)
}

# 전체 SKIP 대분류 (재활용 무관 카테고리)
SKIP_CATEGORIES = {
    "가구류", "고철류", "나무", "도기류", "의류", "자전거", "전자제품", "형광등",
}

# 소분류 한글 → 영어 (파일명용)
SUBCAT_EN: dict[str, str] = {
    # 비닐
    "과자봉지": "snack_bag", "봉투": "bag", "리필용기": "refill_pouch",
    "에어캡": "bubble_wrap", "일회용덮개": "disposable_cover", "포장제": "wrapper",
    # 스티로폼
    "네모트레이": "tray", "스티로폼": "styrofoam", "포장용기": "packaging",
    # 유리병
    "맥주병": "beer_bottle", "소주병": "soju_bottle", "음료수병": "beverage_bottle",
    "물병": "water_bottle", "박카스병": "bacchus_bottle", "기타술병": "liquor_bottle",
    # 종이류
    "신문지": "newspaper", "노트": "notebook", "책자": "book", "종이봉투": "paper_bag",
    "음료수곽": "juice_carton", "상자류": "cardboard_box",
    "신발상자": "shoe_box", "포장상자": "packing_box",
    # 캔류
    "음료수캔": "beverage_can", "맥주캔": "beer_can", "커피캔": "coffee_can",
    "통조림캔": "canned_food", "스팸류": "spam_can", "참기름캔": "sesame_can",
    # 페트병
    "페트병": "pet_bottle", "일회용음료수잔": "disposable_cup",
    # 플라스틱류
    "밀폐용기": "airtight", "대용량플라스틱통": "large_container", "욕실용품": "bathroom",
    # 공통
    "기타": "etc",
}


def map_to_class(category: str, details: str) -> int | None:
    """대분류·소분류(폴더명) → 우리 클래스 ID. None 이면 SKIP."""
    if category in SKIP_CATEGORIES:
        return None
    if details in SKIP_DETAILS.get(category, set()):
        return None

    if category == "비닐":
        return CLASS_ID["plastic_bag"]
    if category == "스티로폼":
        return CLASS_ID["styrofoam"]
    if category == "유리병":
        return CLASS_ID["glass_bottle"]
    if category == "종이류":
        return CLASS_ID["paper"]
    if category == "캔류":
        return CLASS_ID["can"]
    if category == "페트병":
        return CLASS_ID["plastic_container"] if details == "일회용음료수잔" else CLASS_ID["plastic_bottle"]
    if category == "플라스틱류":
        return CLASS_ID["plastic_container"]
    return None


def parse_resolution(res: str) -> tuple[int, int] | None:
    """'1921*1440' → (1921, 1440)"""
    m = re.match(r"\s*(\d+)\s*[\*xX×]\s*(\d+)", res)
    if not m:
        return None
    return int(m.group(1)), int(m.group(2))


def find_image(img_dir: Path, json_filename: str, file_name_field: str | None) -> Path | None:
    """JSON 옆에 대응하는 이미지 파일 탐색."""
    candidates: list[str] = []
    if file_name_field:
        candidates.append(file_name_field)
    stem = Path(json_filename).stem  # "{세션ID}_{N}"
    for ext in (".jpg", ".jpeg", ".JPG", ".JPEG", ".png", ".PNG"):
        candidates.append(f"{stem}{ext}")

    for cand in candidates:
        p = img_dir / cand
        if p.exists():
            return p
    return None


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--outdoor-only", action="store_true",
                        help="JSON PLACE 필드가 '실외' 인 것만 채택")
    parser.add_argument("--max-per-class", type=int, default=0,
                        help="우리 클래스당 최대 이미지 수 (0=제한 없음)")
    parser.add_argument("--limit", type=int, default=0,
                        help="처리할 JSON 최대 개수 (0=전체, 디버깅용)")
    parser.add_argument("--dry-run", action="store_true",
                        help="실제 복사 없이 통계만 출력")
    args = parser.parse_args()

    if not TRASH_ROOT.exists():
        raise SystemExit(f"raw 루트 없음: {TRASH_ROOT}")

    if not args.dry_run:
        DST_IMG.mkdir(parents=True, exist_ok=True)
        DST_LBL.mkdir(parents=True, exist_ok=True)

    print(f"raw 루트: {TRASH_ROOT}")
    print(f"출력:     {DST_IMG.parent}  (이미지/라벨)")
    if args.outdoor_only:
        print("필터:     PLACE='실외' 만 채택")
    if args.max_per_class > 0:
        print(f"상한:     클래스당 최대 {args.max_per_class:,}장")
    if args.dry_run:
        print("모드:     DRY-RUN (복사 안 함)")
    print()

    # Training + Validation 두 split 모두에서 JSON 수집
    # tagged_paths: [(json_path, label_root, src_prefix), ...]
    tagged_paths: list[tuple[Path, Path, str]] = []
    for split_name, label_subdir, src_prefix in SPLIT_DIRS:
        label_root = TRASH_ROOT / split_name / label_subdir
        if not label_root.exists():
            print(f"  [skip] {split_name} 라벨 루트 없음: {label_root}")
            continue
        jsons = sorted({*label_root.rglob("*.Json"), *label_root.rglob("*.json")})
        print(f"  {split_name:<11} JSON {len(jsons):>7,}개  ({label_root.name})")
        for jp in jsons:
            tagged_paths.append((jp, label_root, src_prefix))

    print(f"\n총 JSON: {len(tagged_paths):,}개\n")

    if args.limit > 0:
        tagged_paths = tagged_paths[: args.limit]

    stats = {
        "processed": 0,
        "skip_category": 0,
        "skip_details": 0,
        "skip_indoor": 0,
        "skip_no_image": 0,
        "skip_no_bbox": 0,
        "skip_bad_resolution": 0,
        "skip_max_per_class": 0,
        "skip_invalid_path": 0,
        "by_class": {name: 0 for name in CLASS_NAMES},
        "by_subcat": {name: {} for name in CLASS_NAMES},
    }

    for json_path, label_root, src_prefix in tqdm(tagged_paths, desc="변환"):
        # 경로 파싱: label_root / {대분류} / {소분류} / {세션ID} / {file}.Json
        try:
            rel = json_path.relative_to(label_root)
        except ValueError:
            stats["skip_invalid_path"] += 1
            continue
        parts = rel.parts
        if len(parts) != 4:
            stats["skip_invalid_path"] += 1
            continue
        category, details, session_id, fname = parts

        # 클래스 매핑
        cls_id = map_to_class(category, details)
        if cls_id is None:
            if category in SKIP_CATEGORIES:
                stats["skip_category"] += 1
            else:
                stats["skip_details"] += 1
            continue

        cls_name = CLASS_NAMES[cls_id]

        # 클래스당 상한 도달
        if args.max_per_class > 0 and stats["by_class"][cls_name] >= args.max_per_class:
            stats["skip_max_per_class"] += 1
            continue

        # JSON 파싱
        try:
            with open(json_path, "r", encoding="utf-8") as f:
                data = json.load(f)
        except (json.JSONDecodeError, OSError, UnicodeDecodeError):
            stats["skip_bad_resolution"] += 1
            continue

        # 실외 필터
        if args.outdoor_only and data.get("PLACE") != "실외":
            stats["skip_indoor"] += 1
            continue

        # 해상도
        W_H = parse_resolution(str(data.get("RESOLUTION", "")))
        if W_H is None:
            stats["skip_bad_resolution"] += 1
            continue
        W, H = W_H

        # BBox
        boxes = data.get("Bounding") or []
        yolo_lines: list[str] = []
        for box in boxes:
            try:
                x1, y1 = int(box["x1"]), int(box["y1"])
                x2, y2 = int(box["x2"]), int(box["y2"])
            except (KeyError, ValueError, TypeError):
                continue

            x1, x2 = sorted((x1, x2))
            y1, y2 = sorted((y1, y2))
            bw, bh = x2 - x1, y2 - y1
            if bw <= 0 or bh <= 0:
                continue

            cx = (x1 + bw / 2) / W
            cy = (y1 + bh / 2) / H
            nw, nh = bw / W, bh / H

            cx = max(0.0, min(1.0, cx))
            cy = max(0.0, min(1.0, cy))
            nw = max(0.0, min(1.0, nw))
            nh = max(0.0, min(1.0, nh))

            yolo_lines.append(f"{cls_id} {cx:.6f} {cy:.6f} {nw:.6f} {nh:.6f}")

        if not yolo_lines:
            stats["skip_no_bbox"] += 1
            continue

        # 이미지 경로 (Training 이면 [T원천], Validation 이면 [V원천])
        split_root = label_root.parent  # Trash/Training 또는 Trash/Validation
        img_dir = split_root / f"{src_prefix}{category}_{details}_{details}" / session_id
        src_img = find_image(img_dir, fname, data.get("FILE NAME"))
        if src_img is None:
            stats["skip_no_image"] += 1
            continue

        # 출력 파일명
        details_en = SUBCAT_EN.get(details, details)
        n_match = re.search(r"_(\d+)\.[Jj]son$", fname)
        n_suffix = n_match.group(1) if n_match else "0"
        out_stem = f"{cls_name}_{details_en}_{session_id}_{n_suffix}"
        ext = src_img.suffix.lower()
        if ext == ".jpeg":
            ext = ".jpg"
        dst_img = DST_IMG / f"{out_stem}{ext}"
        dst_lbl = DST_LBL / f"{out_stem}.txt"

        if not args.dry_run:
            if not dst_img.exists():
                shutil.copy2(src_img, dst_img)
            dst_lbl.write_text("\n".join(yolo_lines) + "\n", encoding="utf-8")

        stats["processed"] += 1
        stats["by_class"][cls_name] += 1
        subcat = stats["by_subcat"][cls_name]
        subcat[details_en] = subcat.get(details_en, 0) + 1

    # ── 결과 출력 ──────────────────────────────────────────────────────────────
    print("\n" + "=" * 65)
    print("변환 결과")
    print("=" * 65)
    print(f"  처리 완료:               {stats['processed']:>9,}")
    print(f"  대분류 SKIP:             {stats['skip_category']:>9,}")
    print(f"  소분류 SKIP:             {stats['skip_details']:>9,}")
    print(f"  실내 SKIP:               {stats['skip_indoor']:>9,}")
    print(f"  클래스 상한 SKIP:        {stats['skip_max_per_class']:>9,}")
    print(f"  이미지 누락:             {stats['skip_no_image']:>9,}")
    print(f"  BBox 없음:               {stats['skip_no_bbox']:>9,}")
    print(f"  해상도/JSON 파싱 실패:   {stats['skip_bad_resolution']:>9,}")
    print(f"  경로 형식 오류:          {stats['skip_invalid_path']:>9,}")

    print("\n클래스별 분포 (Dataset B 만):")
    print("-" * 65)
    max_cnt = max(stats["by_class"].values()) if stats["by_class"] else 1
    for name in CLASS_NAMES:
        cnt = stats["by_class"][name]
        bar_len = int(40 * cnt / max_cnt) if max_cnt else 0
        bar = "█" * bar_len
        print(f"  {name:<22} {cnt:>7,}  {bar}")
        for subcat, scnt in sorted(stats["by_subcat"][name].items(), key=lambda x: -x[1]):
            print(f"    └ {subcat:<20} {scnt:>7,}")

    if args.dry_run:
        print(f"\nDRY-RUN — 실제 파일 복사 안 됨")
    else:
        print(f"\n출력: {DST_IMG.parent}")
        print("다음 단계: roboflow_to_yolo.py → split_dataset.py")


if __name__ == "__main__":
    main()
