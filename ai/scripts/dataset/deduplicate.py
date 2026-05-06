"""
_staging/{source}/ 내 중복 이미지 제거 (pHash)

pHash 해밍 거리 ≤ threshold 인 쌍을 중복으로 판단.
중복 그룹에서 알파벳 순 첫 번째를 남기고 나머지 삭제.
이미지 삭제 시 대응 라벨(.txt)도 함께 삭제.

설치: pip install imagehash Pillow

Usage:
  python ai/scripts/dataset/deduplicate.py --source roboflow
  python ai/scripts/dataset/deduplicate.py --source roboflow --dry-run
  python ai/scripts/dataset/deduplicate.py --source roboflow --threshold 8
"""

import argparse
from collections import defaultdict
from pathlib import Path

from PIL import Image
from tqdm import tqdm

try:
    import imagehash
except ImportError:
    raise SystemExit("imagehash 없음. 설치: pip install imagehash")

ROOT = Path(__file__).resolve().parents[2]
STAGE_ROOT = ROOT / "data" / "processed" / "_staging"
IMG_EXTS = {".jpg", ".jpeg", ".png"}

DEFAULT_THRESHOLD = 10


def compute_hashes_list(images: list[Path]) -> dict[Path, imagehash.ImageHash]:
    hashes: dict[Path, imagehash.ImageHash] = {}
    failed: list[Path] = []
    for p in tqdm(images, desc="pHash 계산"):
        try:
            hashes[p] = imagehash.phash(Image.open(p).convert("RGB"))
        except Exception:
            failed.append(p)
    if failed:
        print(f"\n[경고] pHash 계산 실패 {len(failed)}개:")
        for p in failed[:10]:
            print(f"  - {p.name}")
        if len(failed) > 10:
            print(f"  ... 외 {len(failed) - 10}개")
    return hashes


def find_duplicates(
    hashes: dict[Path, imagehash.ImageHash], threshold: int
) -> list[Path]:
    """중복으로 삭제할 파일 목록 반환 (그룹당 첫 번째는 유지)"""
    paths = sorted(hashes.keys())
    to_delete: set[Path] = set()

    for i, p1 in enumerate(tqdm(paths, desc="중복 탐색")):
        if p1 in to_delete:
            continue
        for p2 in paths[i + 1:]:
            if p2 in to_delete:
                continue
            if hashes[p1] - hashes[p2] <= threshold:
                to_delete.add(p2)

    return sorted(to_delete)


def dataset_name(img: Path) -> str:
    """파일명 {cls}__{dataset}__{stem} 에서 dataset 추출"""
    parts = img.stem.split("__")
    return parts[1] if len(parts) >= 3 else "unknown"


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--source", default="roboflow",
                        help="_staging 하위 폴더명 (기본: roboflow)")
    parser.add_argument("--threshold", type=int, default=DEFAULT_THRESHOLD,
                        help=f"pHash 해밍 거리 임계값 (기본: {DEFAULT_THRESHOLD})")
    parser.add_argument("--datasets", nargs="+", metavar="NAME",
                        help="대상 데이터셋 지정 (기본: 전체). 예) --datasets cigarette_butts_1130 cigarette_butts_2036")
    parser.add_argument("--dry-run", action="store_true",
                        help="실제 삭제 없이 통계만 출력")
    args = parser.parse_args()

    stage = STAGE_ROOT / args.source
    img_dir = stage / "images"
    lbl_dir = stage / "labels"

    if not img_dir.exists():
        raise SystemExit(f"images/ 없음: {img_dir}")

    all_imgs = sorted(p for p in img_dir.iterdir() if p.suffix.lower() in IMG_EXTS)
    if args.datasets:
        all_imgs = [p for p in all_imgs if dataset_name(p) in args.datasets]
        print(f"대상 데이터셋: {args.datasets}")

    print(f"대상:      {stage}")
    print(f"threshold: {args.threshold}")
    print(f"총 이미지: {len(all_imgs):,}개\n")

    hashes = compute_hashes_list(all_imgs)
    to_delete = find_duplicates(hashes, args.threshold)

    # 데이터셋별 삭제 통계
    by_dataset: dict[str, int] = defaultdict(int)
    for p in to_delete:
        by_dataset[dataset_name(p)] += 1

    print(f"\n중복 이미지: {len(to_delete):,}개")
    for ds, cnt in sorted(by_dataset.items()):
        print(f"  [{ds}] {cnt:,}개 삭제 예정")

    if args.dry_run:
        print("\nDRY-RUN — 실제 삭제 안 됨")
        return

    deleted_img = deleted_lbl = 0
    for img_path in to_delete:
        img_path.unlink(missing_ok=True)
        deleted_img += 1
        lbl_path = lbl_dir / (img_path.stem + ".txt")
        if lbl_path.exists():
            lbl_path.unlink()
            deleted_lbl += 1

    remaining = sum(1 for p in img_dir.iterdir() if p.suffix.lower() in IMG_EXTS)
    print(f"\n삭제 완료: 이미지 {deleted_img:,}개 / 라벨 {deleted_lbl:,}개")
    print(f"남은 이미지: {remaining:,}개")


if __name__ == "__main__":
    main()
