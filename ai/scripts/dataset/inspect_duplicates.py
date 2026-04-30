"""
deduplicate.py가 중복으로 판단한 쌍을 시각적으로 검증

해밍 거리 버킷별로 샘플을 뽑아 side-by-side 이미지를 생성한다.
사용자가 직접 보고 threshold가 적절한지 판단할 수 있도록.

출력: data/processed/_staging/{source}/_review_duplicates/
       dist_{거리}__{idx}.jpg  ← 거리 별로 정렬됨

Usage:
  python ai/scripts/dataset/inspect_duplicates.py --source roboflow
  python ai/scripts/dataset/inspect_duplicates.py --source roboflow --max-per-bucket 10
  python ai/scripts/dataset/inspect_duplicates.py --source roboflow --threshold 12
"""

import argparse
import random
from collections import defaultdict
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont
from tqdm import tqdm

try:
    import imagehash
except ImportError:
    raise SystemExit("imagehash 없음. 설치: pip install imagehash")

ROOT = Path(__file__).resolve().parents[2]
STAGE_ROOT = ROOT / "data" / "processed" / "_staging"
IMG_EXTS = {".jpg", ".jpeg", ".png"}

DEFAULT_THRESHOLD = 10
DEFAULT_MAX_PER_BUCKET = 5
THUMB_HEIGHT = 400
PAD = 20
HEADER = 70


def compute_hashes(img_dir: Path) -> dict[Path, imagehash.ImageHash]:
    images = sorted(p for p in img_dir.iterdir() if p.suffix.lower() in IMG_EXTS)
    hashes: dict[Path, imagehash.ImageHash] = {}
    for p in tqdm(images, desc="pHash 계산"):
        try:
            hashes[p] = imagehash.phash(Image.open(p).convert("RGB"))
        except Exception:
            pass
    return hashes


def find_duplicate_pairs(
    hashes: dict[Path, imagehash.ImageHash], threshold: int
) -> list[tuple[Path, Path, int]]:
    """(p1, p2, 해밍 거리) 튜플 리스트 반환. p1 < p2 (알파벳 순)."""
    paths = sorted(hashes.keys())
    pairs: list[tuple[Path, Path, int]] = []
    for i, p1 in enumerate(tqdm(paths, desc="중복 쌍 탐색")):
        for p2 in paths[i + 1:]:
            d = hashes[p1] - hashes[p2]
            if d <= threshold:
                pairs.append((p1, p2, d))
    return pairs


def make_side_by_side(p1: Path, p2: Path, dist: int, out_path: Path) -> None:
    """두 이미지를 좌우로 붙이고 상단에 거리/파일명 표시"""
    img1 = Image.open(p1).convert("RGB")
    img2 = Image.open(p2).convert("RGB")
    img1.thumbnail((9999, THUMB_HEIGHT))
    img2.thumbnail((9999, THUMB_HEIGHT))

    total_w = img1.width + img2.width + PAD
    total_h = THUMB_HEIGHT + HEADER

    canvas = Image.new("RGB", (total_w, total_h), "white")
    canvas.paste(img1, (0, HEADER))
    canvas.paste(img2, (img1.width + PAD, HEADER))

    draw = ImageDraw.Draw(canvas)
    try:
        font = ImageFont.truetype("arial.ttf", 16)
        font_small = ImageFont.truetype("arial.ttf", 11)
    except OSError:
        font = ImageFont.load_default()
        font_small = ImageFont.load_default()

    draw.text((10, 8), f"hamming distance = {dist}", fill="red", font=font)
    draw.text((10, 35), p1.name, fill="blue", font=font_small)
    draw.text((img1.width + PAD + 10, 35), p2.name, fill="green", font=font_small)

    canvas.save(out_path, quality=85)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--source", default="roboflow")
    parser.add_argument("--threshold", type=int, default=DEFAULT_THRESHOLD)
    parser.add_argument("--max-per-bucket", type=int, default=DEFAULT_MAX_PER_BUCKET,
                        help=f"거리별 샘플 개수 (기본 {DEFAULT_MAX_PER_BUCKET})")
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    stage = STAGE_ROOT / args.source
    img_dir = stage / "images"
    out_dir = stage / "_review_duplicates"

    if not img_dir.exists():
        raise SystemExit(f"images/ 없음: {img_dir}")

    out_dir.mkdir(parents=True, exist_ok=True)
    # 기존 리뷰 이미지 삭제
    for old in out_dir.glob("*.jpg"):
        old.unlink()

    print(f"대상:           {img_dir}")
    print(f"threshold:      {args.threshold}")
    print(f"max-per-bucket: {args.max_per_bucket}")
    print()

    hashes = compute_hashes(img_dir)
    pairs = find_duplicate_pairs(hashes, args.threshold)

    # 거리별 버킷
    by_dist: dict[int, list[tuple[Path, Path, int]]] = defaultdict(list)
    for pair in pairs:
        by_dist[pair[2]].append(pair)

    print(f"\n중복 쌍 총 {len(pairs):,}개")
    print(f"{'거리':>4}  {'쌍 개수':>8}")
    print("-" * 18)
    for d in sorted(by_dist):
        print(f"{d:>4}  {len(by_dist[d]):>8,}")

    # 샘플 추출 + side-by-side 생성
    rng = random.Random(args.seed)
    saved = 0
    print(f"\nside-by-side 이미지 생성 → {out_dir}")
    for d in sorted(by_dist):
        bucket = by_dist[d]
        sample = rng.sample(bucket, min(args.max_per_bucket, len(bucket)))
        for idx, (p1, p2, dist) in enumerate(sample):
            out_path = out_dir / f"dist_{dist:02d}__{idx:03d}.jpg"
            try:
                make_side_by_side(p1, p2, dist, out_path)
                saved += 1
            except Exception as e:
                print(f"  실패: {p1.name} vs {p2.name} — {e}")

    print(f"\n저장 완료: {saved}개")
    print(f"확인: {out_dir}")


if __name__ == "__main__":
    main()
