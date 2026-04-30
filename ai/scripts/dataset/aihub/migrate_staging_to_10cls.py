"""
_staging/aihub 11클래스 → 10클래스 일회성 마이그레이션
(plastic_cup + plastic_container 통합 → plastic_container)

기존 11클래스:                       신규 10클래스:
  0  cigarette                         0  cigarette
  1  bottle_cap                        1  bottle_cap
  2  plastic_bag                       2  plastic_bag
  3  paper                             3  paper
  4  plastic_bottle                    4  plastic_bottle
  5  can                               5  can
  6  plastic_cup        ─┐             6  plastic_container (cup + container 통합)
  7  plastic_container  ─┘             7  styrofoam
  8  styrofoam                         8  glass_bottle
  9  glass_bottle                      9  straw
  10 straw

작업:
  1. 고아 라벨 청소 (이미지가 없는 .txt 삭제)
       └ 수동으로 이미지만 삭제한 경우 라벨이 남아 있을 수 있음
  2. 라벨 파일(.txt) 클래스 ID 재매핑
       6→6 (cup→container), 7→6 (container→container),
       8→7, 9→8, 10→9
  3. plastic_cup_* 파일명 → plastic_container_* (이미지 + 라벨)

수동 정제 결과는 보존됨 (재변환 X).
"""

import argparse
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
STAGE = ROOT / "data" / "processed" / "_staging" / "aihub"
IMG_DIR = STAGE / "images"
LBL_DIR = STAGE / "labels"

# 구 클래스 ID → 신 클래스 ID
CLASS_REMAP = {
    0: 0,   # cigarette
    1: 1,   # bottle_cap
    2: 2,   # plastic_bag
    3: 3,   # paper
    4: 4,   # plastic_bottle
    5: 5,   # can
    6: 6,   # plastic_cup → plastic_container
    7: 6,   # plastic_container → plastic_container
    8: 7,   # styrofoam
    9: 8,   # glass_bottle
    10: 9,  # straw
}

OLD_PREFIX = "plastic_cup"
NEW_PREFIX = "plastic_container"

IMG_EXTS = {".jpg", ".jpeg", ".png"}


def remap_label_file(lbl: Path, dry_run: bool) -> bool:
    """라벨 파일 클래스 ID 재매핑. 변경 발생하면 True."""
    try:
        text = lbl.read_text(encoding="utf-8")
    except (OSError, UnicodeDecodeError):
        return False

    new_lines: list[str] = []
    changed = False
    for line in text.splitlines():
        stripped = line.strip()
        if not stripped:
            continue
        parts = stripped.split()
        try:
            old_cls = int(parts[0])
        except (ValueError, IndexError):
            new_lines.append(stripped)
            continue
        new_cls = CLASS_REMAP.get(old_cls, old_cls)
        if new_cls != old_cls:
            changed = True
            parts[0] = str(new_cls)
        new_lines.append(" ".join(parts))

    if changed and not dry_run:
        lbl.write_text("\n".join(new_lines) + "\n", encoding="utf-8")
    return changed


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--dry-run", action="store_true",
                        help="실제 파일 변경 없이 통계만 출력")
    args = parser.parse_args()

    if not IMG_DIR.exists() or not LBL_DIR.exists():
        raise SystemExit(f"_staging/aihub 없음: {STAGE}")

    print(f"대상: {STAGE}")
    if args.dry_run:
        print("모드: DRY-RUN\n")
    else:
        print()

    # ── 1. 고아 라벨 청소 (이미지 없는 .txt 삭제) ──────────────────────────────
    img_stems = {p.stem for p in IMG_DIR.iterdir()
                 if p.suffix.lower() in IMG_EXTS}
    all_labels = sorted(LBL_DIR.glob("*.txt"))
    orphan_labels = [lbl for lbl in all_labels if lbl.stem not in img_stems]
    print(f"[1/3] 고아 라벨 청소")
    print(f"  이미지: {len(img_stems):,}개")
    print(f"  라벨:   {len(all_labels):,}개")
    print(f"  고아 라벨(이미지 없음): {len(orphan_labels):,}개")
    if not args.dry_run:
        for lbl in orphan_labels:
            lbl.unlink()
    print()

    # ── 2. 라벨 파일 클래스 ID 재매핑 ──────────────────────────────────────────
    lbl_files = sorted(LBL_DIR.glob("*.txt"))
    print(f"[2/3] 라벨 파일 클래스 ID 재매핑 ({len(lbl_files):,}개)")

    relabeled = 0
    for lbl in lbl_files:
        if remap_label_file(lbl, args.dry_run):
            relabeled += 1
    print(f"  재매핑된 라벨: {relabeled:,}개\n")

    # ── 3. plastic_cup_* → plastic_container_* 파일명 변경 ─────────────────────
    cup_imgs = sorted(IMG_DIR.glob(f"{OLD_PREFIX}_*"))
    cup_lbls = sorted(LBL_DIR.glob(f"{OLD_PREFIX}_*"))
    print(f"[3/3] {OLD_PREFIX}_* → {NEW_PREFIX}_* 파일명 변경")
    print(f"  이미지: {len(cup_imgs):,}개")
    print(f"  라벨:   {len(cup_lbls):,}개")

    renamed_img, renamed_lbl, conflicts = 0, 0, 0

    def rename(p: Path) -> int:
        nonlocal conflicts
        new_name = NEW_PREFIX + p.name[len(OLD_PREFIX):]
        new_path = p.parent / new_name
        if new_path.exists():
            conflicts += 1
            return 0
        if not args.dry_run:
            p.rename(new_path)
        return 1

    for img in cup_imgs:
        renamed_img += rename(img)
    for lbl in cup_lbls:
        renamed_lbl += rename(lbl)

    print(f"  rename 완료: 이미지 {renamed_img:,} / 라벨 {renamed_lbl:,}")
    if conflicts:
        print(f"  ⚠ 충돌(이미 존재): {conflicts:,}개 — 수동 확인 필요")

    # ── 3. 사후 통계 ───────────────────────────────────────────────────────────
    if not args.dry_run:
        print("\n[검증] 라벨 파일 클래스 ID 분포:")
        cnt = Counter()
        for lbl in LBL_DIR.glob("*.txt"):
            try:
                with open(lbl, "r", encoding="utf-8") as f:
                    for line in f:
                        line = line.strip()
                        if not line:
                            continue
                        cnt[int(line.split()[0])] += 1
                        break
            except (OSError, ValueError):
                continue
        for cls_id in sorted(cnt):
            print(f"  class {cls_id}: {cnt[cls_id]:>7,}")

    if args.dry_run:
        print("\nDRY-RUN — 실제 변경 안 됨")
    else:
        print("\n마이그레이션 완료. _staging/aihub 이제 10클래스 기준.")


if __name__ == "__main__":
    main()
