"""
_filtered_cigarette_strict/ → _staging/roboflow/ 복원

수동 검수 후 남은 좋은 이미지+라벨 쌍을 _staging/roboflow/ 로 되돌린다.
이미지와 라벨이 모두 존재하는 쌍만 복원 (이미지만 있으면 skip).

Usage:
  # 확인 (이동 없음)
  python restore_filtered.py --dry-run

  # 실제 복원
  python restore_filtered.py

  # 다른 filtered 폴더 지정
  python restore_filtered.py --filtered-dir _filtered_cigarette
"""

import argparse
import shutil
from pathlib import Path

_AI_ROOT = Path(__file__).resolve().parents[2]
STAGING = _AI_ROOT / "data" / "processed" / "_staging"
IMG_EXTS = {".jpg", ".jpeg", ".png", ".JPG", ".JPEG", ".PNG"}
CATEGORIES = ["small", "studio", "dark"]
SOURCE = "roboflow"


def main() -> None:
    parser = argparse.ArgumentParser(description="필터링된 이미지+라벨을 _staging/roboflow/ 로 복원")
    parser.add_argument("--filtered-dir", default="_filtered_cigarette_strict",
                        help="복원 대상 폴더명 (default: _filtered_cigarette_strict)")
    parser.add_argument("--dry-run", action="store_true",
                        help="이동 없이 복원 대상 목록만 출력")
    args = parser.parse_args()

    filtered_root = STAGING / args.filtered_dir

    if not filtered_root.exists():
        raise SystemExit(f"폴더 없음: {filtered_root}")

    dst_img_dir = STAGING / SOURCE / "images"
    dst_lbl_dir = STAGING / SOURCE / "labels"

    restored = 0
    skipped_no_label = 0
    skipped_exists = 0

    for category in CATEGORIES:
        img_dir = filtered_root / category / "images"
        lbl_dir = filtered_root / category / "labels"
        if not img_dir.exists():
            continue

        for img_path in sorted(img_dir.iterdir()):
            if img_path.suffix not in IMG_EXTS:
                continue

            lbl_path = lbl_dir / (img_path.stem + ".txt")
            if not lbl_path.exists():
                skipped_no_label += 1
                if args.dry_run:
                    print(f"  [skip-no-label] {category}/{img_path.name}")
                continue

            dst_img = dst_img_dir / img_path.name
            dst_lbl = dst_lbl_dir / lbl_path.name
            if dst_img.exists() or dst_lbl.exists():
                skipped_exists += 1
                if args.dry_run:
                    print(f"  [skip-exists ] {category}/{img_path.name}")
                continue

            if args.dry_run:
                print(f"  [{category:<6}] {img_path.name}")
            else:
                dst_img_dir.mkdir(parents=True, exist_ok=True)
                dst_lbl_dir.mkdir(parents=True, exist_ok=True)
                shutil.move(str(img_path), dst_img)
                shutil.move(str(lbl_path), dst_lbl)

            restored += 1

    print(f"\n=== 복원 {'예정' if args.dry_run else '완료'} ===")
    print(f"  복원: {restored}개  →  _staging/{SOURCE}/")
    if skipped_no_label:
        print(f"  라벨 없어 skip: {skipped_no_label}개")
    if skipped_exists:
        print(f"  대상에 이미 존재 skip: {skipped_exists}개")

    if args.dry_run:
        print("\n  ※ dry-run 모드: 실제 이동 없음. 확인 후 --dry-run 없이 실행하세요.")
    else:
        print("\n다음 단계:")
        print("  python ai/scripts/dataset/split_dataset.py")


if __name__ == "__main__":
    main()
