"""
고아 라벨(.txt) 삭제 유틸리티

수동으로 이미지만 삭제했을 때 대응되는 라벨이 남으면 학습에 노이즈가 됨.

Usage:
  # _staging flat 구조 (images/ + labels/)
  python ai/scripts/dataset/cleanup_orphan_labels.py --staging taco
  python ai/scripts/dataset/cleanup_orphan_labels.py --staging aihub --dry-run

  # raw roboflow 구조 (train/valid/test 스플릿)
  python ai/scripts/dataset/cleanup_orphan_labels.py --roboflow data/raw/roboflow/bottle_cap_2
  python ai/scripts/dataset/cleanup_orphan_labels.py --roboflow data/raw/roboflow/bottle_cap_2 --dry-run
"""

import argparse
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
STAGE_ROOT = ROOT / "data" / "processed" / "_staging"
IMG_EXTS = {".jpg", ".jpeg", ".png"}


def cleanup_pair(img_dir: Path, lbl_dir: Path, dry_run: bool) -> tuple[int, int, int]:
    """(이미지수, 총라벨수, 삭제수) 반환"""
    img_stems = {p.stem for p in img_dir.iterdir() if p.suffix.lower() in IMG_EXTS}
    all_labels = sorted(lbl_dir.glob("*.txt"))
    orphans = [lbl for lbl in all_labels if lbl.stem not in img_stems]
    if not dry_run:
        for lbl in orphans:
            lbl.unlink()
    return len(img_stems), len(all_labels), len(orphans)


def run_staging(source: str, dry_run: bool) -> None:
    stage = STAGE_ROOT / source
    img_dir = stage / "images"
    lbl_dir = stage / "labels"
    if not img_dir.exists() or not lbl_dir.exists():
        raise SystemExit(f"images/ 또는 labels/ 없음: {stage}")
    imgs, labels, deleted = cleanup_pair(img_dir, lbl_dir, dry_run)
    suffix = " (dry-run)" if dry_run else ""
    print(f"대상: {stage}")
    print(f"  이미지: {imgs:,}  라벨: {labels:,}  고아 삭제: {deleted:,}{suffix}")


def run_roboflow(dataset_dir: Path, dry_run: bool) -> None:
    splits = [s for s in ("train", "valid", "test") if (dataset_dir / s).exists()]
    total_deleted = 0
    print(f"대상: {dataset_dir}")
    for split in splits:
        img_dir = dataset_dir / split / "images"
        lbl_dir = dataset_dir / split / "labels"
        if not img_dir.exists() or not lbl_dir.exists():
            print(f"  [{split}] images/ 또는 labels/ 없음 — skip")
            continue
        imgs, labels, deleted = cleanup_pair(img_dir, lbl_dir, dry_run)
        total_deleted += deleted
        suffix = " (dry-run)" if dry_run else ""
        print(f"  [{split}] 이미지: {imgs:,}  라벨: {labels:,}  고아 삭제: {deleted:,}{suffix}")
    print(f"\n합계 삭제: {total_deleted:,}개{' (dry-run)' if dry_run else ''}")


def main() -> None:
    parser = argparse.ArgumentParser()
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--staging", metavar="SOURCE",
                       help="_staging 소스명 (aihub / roboflow / taco)")
    group.add_argument("--roboflow", metavar="DATASET_DIR",
                       help="raw roboflow 데이터셋 루트 (프로젝트 루트 기준 상대경로 가능)")
    parser.add_argument("--dry-run", action="store_true", help="실제 삭제 없이 통계만 출력")
    args = parser.parse_args()

    if args.staging:
        run_staging(args.staging, args.dry_run)
    else:
        dataset_dir = Path(args.roboflow)
        if not dataset_dir.is_absolute():
            dataset_dir = ROOT / dataset_dir
        if not dataset_dir.exists():
            raise SystemExit(f"경로가 없습니다: {dataset_dir}")
        run_roboflow(dataset_dir, args.dry_run)


if __name__ == "__main__":
    main()
