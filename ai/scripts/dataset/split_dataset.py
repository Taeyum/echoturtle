"""
_staging/{aihub,roboflow,...}/ → train/val/test 매니페스트 생성

파일 복사 대신 텍스트 파일에 경로 목록만 작성한다 (디스크 절약 + Ultralytics 호환).
경로는 PROCESSED 기준 상대 경로 + posix 슬래시 → 로컬/GPU 서버 어디서나 동일 작동.

구조:
  data/processed/
  ├── _staging/
  │   ├── aihub/{images,labels}/
  │   └── roboflow/{images,labels}/
  ├── train.txt    ← _staging/.../images/xxx.jpg  형식 (상대 경로)
  ├── val.txt
  └── test.txt

설계 원칙:
- **세션 단위 stratification**: 같은 세션(=같은 물체)의 view 들은 반드시 같은 split.
    → AI Hub 5방향 데이터로 인한 train/val 누수(leakage) 방지.
- **per-session cap**: 세션당 N 장만 사용 (overfitting 완화).
- **per-class cap**: train 에만 적용. val/test 는 자연 분포 유지 (실제 평가 의도 반영).
- **고정 seed**: 재현 가능.
- **idempotent**: 매번 매니페스트 덮어쓰기.

Usage:
  python ai/scripts/dataset/split_dataset.py
  python ai/scripts/dataset/split_dataset.py --per-session 2 --max-per-class 3000
"""

import argparse
import random
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PROCESSED = ROOT / "data" / "processed"
STAGE_ROOT = PROCESSED / "_staging"

SPLITS = ("train", "val", "test")
IMG_EXTS = (".jpg", ".jpeg", ".png")


def primary_class(label_path: Path) -> int | None:
    """라벨 파일 첫 줄의 클래스 ID. 비어있거나 파싱 실패 시 None."""
    try:
        with open(label_path, "r", encoding="utf-8") as f:
            for line in f:
                line = line.strip()
                if not line:
                    continue
                return int(line.split()[0])
    except (OSError, ValueError):
        return None
    return None


def collect_pairs(stage_root: Path) -> list[tuple[Path, Path, str]]:
    """_staging/{source}/{images,labels}/ 에서 (img, lbl, source) 수집."""
    pairs: list[tuple[Path, Path, str]] = []
    if not stage_root.exists():
        return pairs

    for source_dir in sorted(stage_root.iterdir()):
        if not source_dir.is_dir():
            continue
        img_dir = source_dir / "images"
        lbl_dir = source_dir / "labels"
        if not img_dir.exists() or not lbl_dir.exists():
            continue

        source = source_dir.name
        for img in sorted(img_dir.iterdir()):
            if img.suffix.lower() not in IMG_EXTS:
                continue
            lbl = lbl_dir / (img.stem + ".txt")
            if lbl.exists():
                pairs.append((img, lbl, source))
    return pairs


def session_key(img: Path, src: str) -> str:
    """같은 물체의 여러 view 가 동일 키를 갖도록 stem 끝의 _N 을 떼낸다.

    AI Hub 파일명: {prefix}_{N}.jpg → 'aihub::{prefix}' (5뷰 모두 같은 키)
      예) can_beer_can_22_X001_C013_1020_0.jpg
          can_beer_can_22_X001_C013_1020_4.jpg → 둘 다 같은 키
    그 외 소스(roboflow 등): stem 자체를 키로 사용 (각 이미지가 1세션).
    """
    stem = img.stem
    if src == "aihub":
        head, _, tail = stem.rpartition("_")
        if head and tail.isdigit():
            return f"{src}::{head}"
    return f"{src}::{stem}"


def group_by_session(
    pairs: list[tuple[Path, Path, str]],
) -> dict[str, list[tuple[Path, Path, str]]]:
    groups: dict[str, list[tuple[Path, Path, str]]] = defaultdict(list)
    for img, lbl, src in pairs:
        groups[session_key(img, src)].append((img, lbl, src))
    return groups


def materialize_split(
    groups: dict[str, list[tuple[Path, Path, str]]],
    keys: list[str],
    per_session: int,
    rng: random.Random,
) -> list[tuple[Path, Path, str]]:
    """세션 키 목록 → 실제 페어 목록. per_session>0 이면 세션당 N 장만 샘플링."""
    out: list[tuple[Path, Path, str]] = []
    for sk in keys:
        items = list(groups[sk])     # 원본 보존을 위해 복사
        rng.shuffle(items)
        if per_session > 0:
            items = items[:per_session]
        out.extend(items)
    return out


def cap_per_class(
    pairs: list[tuple[Path, Path, str]],
    max_per_class: int,
    rng: random.Random,
) -> list[tuple[Path, Path, str]]:
    """클래스(라벨 첫 줄)당 최대 N 장으로 샘플링."""
    by_cls: dict[int, list[tuple[Path, Path, str]]] = defaultdict(list)
    skipped = 0
    for img, lbl, src in pairs:
        cls = primary_class(lbl)
        if cls is None:
            skipped += 1
            continue
        by_cls[cls].append((img, lbl, src))

    if skipped:
        print(f"  [경고] primary_class 추출 실패 {skipped:,} 장 — cap 단계에서 제외")

    sampled: list[tuple[Path, Path, str]] = []
    for cls in sorted(by_cls):
        items = by_cls[cls]
        rng.shuffle(items)
        sampled.extend(items[:max_per_class])
    return sampled


def class_distribution(
    pairs: list[tuple[Path, Path, str]],
) -> Counter:
    c: Counter[int] = Counter()
    for _, lbl, _ in pairs:
        cls = primary_class(lbl)
        if cls is not None:
            c[cls] += 1
    return c


def write_manifest(
    out_path: Path,
    pairs: list[tuple[Path, Path, str]],
    base_dir: Path,
) -> None:
    """경로를 base_dir 기준 상대 + posix 슬래시로 변환해 한 줄씩 작성."""
    lines = (img.relative_to(base_dir).as_posix() for img, _, _ in pairs)
    out_path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def print_dist(label: str, dist: Counter) -> None:
    if not dist:
        print(f"  {label}: 비어있음")
        return
    total = sum(dist.values())
    print(f"  {label} (총 {total:,}장):")
    for cls in sorted(dist):
        print(f"    cls {cls}: {dist[cls]:>6,}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--train", type=float, default=0.8)
    parser.add_argument("--val",   type=float, default=0.1)
    parser.add_argument("--test",  type=float, default=0.1)
    parser.add_argument("--seed",  type=int,   default=42)
    parser.add_argument("--per-session", type=int, default=0,
                        help="세션당 최대 이미지 수 (0=제한 없음). AI Hub 5뷰 → N 장만")
    parser.add_argument("--max-per-class", type=int, default=0,
                        help="train 클래스당 최대 이미지 수 (0=제한 없음). val/test 미적용")
    parser.add_argument("--out-dir", type=str, default=None,
                        help="매니페스트 출력 경로 (기본: data/processed/). 예) _manifests/exp2")
    parser.add_argument("--dry-run", action="store_true",
                        help="분포만 출력하고 실제 파일은 작성하지 않음")
    args = parser.parse_args()

    ratios = (args.train, args.val, args.test)
    if abs(sum(ratios) - 1.0) > 1e-6:
        raise SystemExit(f"비율 합이 1.0 이 아님: {ratios}")

    if not STAGE_ROOT.exists():
        raise SystemExit(
            f"_staging 이 없습니다: {STAGE_ROOT}\n"
            "먼저 aihub_to_yolo.py / roboflow_to_yolo.py 를 실행하세요."
        )

    # 1. 페어 수집
    pairs = collect_pairs(STAGE_ROOT)
    if not pairs:
        raise SystemExit(f"수집된 (이미지, 라벨) 쌍이 없습니다: {STAGE_ROOT}")

    src_counts: Counter[str] = Counter(src for _, _, src in pairs)
    print("소스별 수집:")
    for src, cnt in sorted(src_counts.items()):
        print(f"  {src:<12} {cnt:>7,} 장")
    print(f"  {'합계':<12} {len(pairs):>7,} 장\n")

    # 2. 세션 단위 그룹핑 + 세션 셔플 + 분할
    groups = group_by_session(pairs)
    print(f"고유 세션: {len(groups):,}개\n")

    session_keys = sorted(groups.keys())
    rng = random.Random(args.seed)
    rng.shuffle(session_keys)

    n = len(session_keys)
    n_train_sess = int(n * args.train)
    n_val_sess = int(n * args.val)
    train_keys = session_keys[:n_train_sess]
    val_keys = session_keys[n_train_sess:n_train_sess + n_val_sess]
    test_keys = session_keys[n_train_sess + n_val_sess:]

    print(f"세션 분할: train {len(train_keys):,} / val {len(val_keys):,} / test {len(test_keys):,}\n")

    # 3. 각 split materialize (per_session cap 적용)
    train_pairs = materialize_split(groups, train_keys, args.per_session, rng)
    val_pairs = materialize_split(groups, val_keys, args.per_session, rng)
    test_pairs = materialize_split(groups, test_keys, args.per_session, rng)

    if args.per_session > 0:
        print(f"per-session={args.per_session} 적용 후:")
        print(f"  train {len(train_pairs):>7,}  val {len(val_pairs):>7,}  test {len(test_pairs):>7,}\n")

    # 4. train 만 per-class cap
    if args.max_per_class > 0:
        before = len(train_pairs)
        train_pairs = cap_per_class(train_pairs, args.max_per_class, rng)
        print(f"train per-class={args.max_per_class:,} 적용: {before:,} → {len(train_pairs):,}\n")

    # 5. 매니페스트 작성
    out_dir = (PROCESSED / args.out_dir) if args.out_dir else PROCESSED
    out_dir.mkdir(parents=True, exist_ok=True)
    splits = {"train": train_pairs, "val": val_pairs, "test": test_pairs}
    print("매니페스트:")
    for split, items in splits.items():
        out = out_dir / f"{split}.txt"
        if not args.dry_run:
            write_manifest(out, items, PROCESSED)
        print(f"  {out.name:<10} {len(items):>7,} 장")
    if args.dry_run:
        print("\n  ※ dry-run 모드: 파일 작성 없음")
    else:
        print(f"  출력 경로: {out_dir}")

    # 6. 클래스 분포 (검증용)
    print("\n클래스 분포:")
    print_dist("train", class_distribution(train_pairs))
    print_dist("val  ", class_distribution(val_pairs))
    print_dist("test ", class_distribution(test_pairs))

    print("\n다음 단계:")
    print("  python ai/scripts/dataset/package_for_gpu.py")


if __name__ == "__main__":
    main()
