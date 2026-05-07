"""
매니페스트에 등록된 이미지 + 라벨만 tar.gz 로 묶기

_staging/ 전체 복사 대신 train/val/test.txt 에 실제 등록된 파일만 포함.
→ 전송 크기 최소화 (cap 적용 후 ~30k 장 기준 약 5 GB 예상).

출력: data/processed/dataset_gpu_{YYYYMMDD}.tar.gz

내부 구조 (tar 루트 = PROCESSED 기준 상대 경로):
  _staging/{source}/images/*.jpg
  _staging/{source}/labels/*.txt
  _manifests/{exp}/train.txt val.txt test.txt   ← yaml 경로와 일치
  unified_9cls.yaml (또는 지정 yaml, 루트에 평탄화)

GPU 서버에서:
  tar xzf dataset_gpu_YYYYMMDD.tar.gz -C /data/turtle/dataset_gpu/
  # yaml 의 path 를 해제 경로로 수정 후 학습 시작

Usage:
  # exp2 (기본)
  python ai/scripts/dataset/package_for_gpu.py

  # exp1
  python ai/scripts/dataset/package_for_gpu.py \
    --manifest-dir _manifests/exp1 --yaml unified_10cls.yaml

  # 출력 경로 지정
  python ai/scripts/dataset/package_for_gpu.py --output /tmp/dataset.tar.gz
"""

import argparse
import tarfile
from datetime import datetime
from pathlib import Path

from tqdm import tqdm

ROOT = Path(__file__).resolve().parents[2]
PROCESSED = ROOT / "data" / "processed"
YAML_DIR = ROOT / "configs" / "dataset"

DEFAULT_MANIFEST_DIR = "_manifests/exp2"
DEFAULT_YAML = "unified_9cls.yaml"


def collect_paths(processed: Path, manifest_dir: Path) -> set[Path]:
    """train/val/test.txt 에 등록된 이미지 + 대응 라벨 경로 수집."""
    paths: set[Path] = set()
    missing_imgs = missing_lbls = 0

    for split in ("train", "val", "test"):
        manifest = manifest_dir / f"{split}.txt"
        if not manifest.exists():
            print(f"[경고] {manifest} 없음 — 건너뜀")
            continue
        for line in manifest.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line:
                continue
            img = processed / line
            if img.exists():
                paths.add(img)
            else:
                missing_imgs += 1
                continue
            lbl = img.parent.parent / "labels" / (img.stem + ".txt")
            if lbl.exists():
                paths.add(lbl)
            else:
                missing_lbls += 1

    if missing_imgs:
        print(f"[경고] 이미지 누락 {missing_imgs:,}개 — 매니페스트와 _staging 불일치")
    if missing_lbls:
        print(f"[경고] 라벨 누락 {missing_lbls:,}개 — 이미지만 포함됨")

    return paths


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest-dir", default=DEFAULT_MANIFEST_DIR,
                        help=f"매니페스트 폴더 (data/processed/ 기준 상대경로, 기본: {DEFAULT_MANIFEST_DIR})")
    parser.add_argument("--yaml", default=DEFAULT_YAML,
                        help=f"번들할 yaml 파일명 (기본: {DEFAULT_YAML})")
    parser.add_argument("--output", default=None,
                        help="출력 파일 경로 (기본: data/processed/dataset_gpu_YYYYMMDD.tar.gz)")
    parser.add_argument("--no-date", action="store_true",
                        help="파일명에 날짜 생략 → dataset_gpu.tar.gz")
    parser.add_argument("--compresslevel", type=int, default=1,
                        help="gzip 압축 레벨 1~9 (기본 1: JPG 는 거의 안 줄어드므로 빠르게)")
    args = parser.parse_args()

    manifest_dir = PROCESSED / args.manifest_dir
    yaml_src = YAML_DIR / args.yaml

    if not PROCESSED.exists():
        raise SystemExit(f"data/processed/ 없음: {PROCESSED}")
    if not manifest_dir.exists():
        raise SystemExit(f"매니페스트 폴더 없음: {manifest_dir}")

    exp_name = manifest_dir.name  # 예: _manifests/exp2 → "exp2"
    if args.output:
        out_path = Path(args.output)
    elif args.no_date:
        out_path = PROCESSED / f"dataset_gpu_{exp_name}.tar.gz"
    else:
        date_str = datetime.now().strftime("%Y%m%d")
        out_path = PROCESSED / f"dataset_gpu_{exp_name}_{date_str}.tar.gz"
    out_path.parent.mkdir(parents=True, exist_ok=True)

    print(f"매니페스트: {manifest_dir}")
    print(f"yaml:       {yaml_src.name}\n")

    # 이미지 + 라벨 수집
    data_paths = collect_paths(PROCESSED, manifest_dir)
    if not data_paths:
        raise SystemExit("수집된 파일이 없습니다. split_dataset.py 를 먼저 실행하세요.")

    # 매니페스트 목록
    manifests = [manifest_dir / f"{s}.txt" for s in ("train", "val", "test")]
    manifests = [p for p in manifests if p.exists()]

    all_paths = sorted(data_paths) + manifests
    if yaml_src.exists():
        all_paths.append(yaml_src)

    imgs = sum(1 for p in data_paths if p.suffix.lower() in {".jpg", ".jpeg", ".png"})
    lbls = len(data_paths) - imgs
    print(f"이미지: {imgs:,}개  라벨: {lbls:,}개  매니페스트: {len(manifests)}개"
          f"  yaml: {'O' if yaml_src.exists() else 'X'}")
    print(f"총 {len(all_paths):,}개 → {out_path.name} (compresslevel={args.compresslevel})\n")

    with tarfile.open(out_path, "w:gz", compresslevel=args.compresslevel) as tar:
        for p in tqdm(all_paths, desc="압축"):
            if p == yaml_src:
                arcname = yaml_src.name
            else:
                arcname = p.relative_to(PROCESSED).as_posix()
            tar.add(p, arcname=arcname)

    size_mb = out_path.stat().st_size / 1_048_576
    print(f"\n완료: {out_path}")
    print(f"크기:  {size_mb:.1f} MB")
    print("\nGPU 서버 압축 해제:")
    print(f"  mkdir -p /data/turtle/dataset_gpu")
    print(f"  tar xzf {out_path.name} -C /data/turtle/dataset_gpu/")
    print(f"  # {yaml_src.name} 의 path 를 /data/turtle/dataset_gpu 로 수정")


if __name__ == "__main__":
    main()
