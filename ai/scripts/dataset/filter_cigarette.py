"""
담배(cigarette) 학습 이미지 필터 스크립트

필터 기준:
  small : 담배 bbox 짧은 변 min(w, h) < --min-side (default 0.02)
          → 로봇 카메라로 식별 불가한 원거리 촬영 제거
  studio: bbox 제외 배경 영역의 평균 밝기 > --bright-mean AND 표준편차 < --bright-std
          → 흰 배경 스튜디오 촬영 제거
  dark  : 전체 이미지 평균 밝기 < --dark-mean (default 60)
          → 야간/극단적 저조도 촬영 제거

동작:
  - 삭제 없이 이동만 (image + label 쌍 모두 이동)
  - train/val/test.txt 에서 이동된 경로 제거
  - 이미지 안의 담배 bbox 가 모두 기준 미달일 때만 필터링
    (일부만 작아도 큰 담배가 있으면 유지)

이동 대상 폴더:
  _staging/_filtered_cigarette/small/{images,labels}/
  _staging/_filtered_cigarette/studio/{images,labels}/
  _staging/_filtered_cigarette/dark/{images,labels}/

실행 예시:
  # 실제 이동 전 확인 (dry-run)
  python filter_cigarette.py --dry-run

  # 실제 필터링
  python filter_cigarette.py
"""

import argparse
import shutil
from collections import defaultdict
from pathlib import Path

import cv2
import numpy as np

CIGARETTE_CLS = 0
_MIN_SIDE = 0.02
_BRIGHT_MEAN = 210
_BRIGHT_STD = 35
_DARK_MEAN = 60

_AI_ROOT = Path(__file__).resolve().parents[2]  # ai/
STAGING = _AI_ROOT / "data" / "processed" / "_staging"
PROCESSED = _AI_ROOT / "data" / "processed"
SOURCES = ["aihub", "roboflow", "taco"]
MANIFESTS = ["train.txt", "val.txt", "test.txt"]
IMG_EXTS = {".jpg", ".jpeg", ".png", ".JPG", ".JPEG", ".PNG"}


def _parse_labels(path: Path) -> list[dict]:
    rows = []
    for line in path.read_text(encoding="utf-8").strip().splitlines():
        parts = line.split()
        if len(parts) != 5:
            continue
        cls, cx, cy, w, h = int(parts[0]), *map(float, parts[1:])
        rows.append({"cls": cls, "cx": cx, "cy": cy, "w": w, "h": h})
    return rows


def _find_image(img_dir: Path, stem: str) -> Path | None:
    for ext in IMG_EXTS:
        p = img_dir / (stem + ext)
        if p.exists():
            return p
    return None


def _is_small(boxes: list[dict], min_side: float) -> bool:
    """이미지 안의 모든 담배 bbox 짧은 변이 min_side 미만이면 True."""
    cig = [b for b in boxes if b["cls"] == CIGARETTE_CLS]
    return bool(cig) and all(min(b["w"], b["h"]) < min_side for b in cig)


def _is_studio(img_path: Path, boxes: list[dict], bright_mean: float, bright_std: float) -> bool:
    """bbox 바깥 배경이 밝고 균일하면 True (흰 배경 스튜디오 샷)."""
    img = cv2.imread(str(img_path))
    if img is None:
        return False
    h_px, w_px = img.shape[:2]

    # 모든 bbox 영역을 배경 마스크에서 제외
    mask = np.ones((h_px, w_px), dtype=bool)
    for b in boxes:
        x1 = max(0, int((b["cx"] - b["w"] / 2) * w_px))
        y1 = max(0, int((b["cy"] - b["h"] / 2) * h_px))
        x2 = min(w_px, int((b["cx"] + b["w"] / 2) * w_px))
        y2 = min(h_px, int((b["cy"] + b["h"] / 2) * h_px))
        mask[y1:y2, x1:x2] = False

    gray = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
    bg = gray[mask]
    if bg.size < 500:  # 배경 픽셀이 너무 적으면 판단 불가
        return False

    return float(bg.mean()) > bright_mean and float(bg.std()) < bright_std


def _brightness(img_path: Path) -> float | None:
    """전체 이미지 평균 밝기 (grayscale). 읽기 실패 시 None."""
    img = cv2.imread(str(img_path))
    if img is None:
        return None
    return float(cv2.cvtColor(img, cv2.COLOR_BGR2GRAY).mean())


def _move_pair(img_path: Path, lbl_path: Path, dest: Path) -> None:
    (dest / "images").mkdir(parents=True, exist_ok=True)
    (dest / "labels").mkdir(parents=True, exist_ok=True)
    shutil.move(str(img_path), dest / "images" / img_path.name)
    if lbl_path.exists():
        shutil.move(str(lbl_path), dest / "labels" / lbl_path.name)


def _update_manifests(removed: set[str]) -> None:
    for fname in MANIFESTS:
        mpath = PROCESSED / fname
        if not mpath.exists():
            continue
        lines = mpath.read_text(encoding="utf-8").splitlines()
        kept = [l for l in lines if l.strip() not in removed]
        n_removed = len(lines) - len(kept)
        if n_removed:
            mpath.write_text("\n".join(kept) + "\n", encoding="utf-8")
            print(f"  {fname}: {n_removed}개 경로 제거")


def main() -> None:
    parser = argparse.ArgumentParser(description="담배 이미지 품질 필터 (이동만, 삭제 없음)")
    parser.add_argument("--min-side", type=float, default=_MIN_SIDE,
                        help=f"작은 담배 필터: min(w,h) 임계값 (default: {_MIN_SIDE})")
    parser.add_argument("--bright-mean", type=float, default=_BRIGHT_MEAN,
                        help=f"스튜디오 필터: 배경 평균 밝기 (default: {_BRIGHT_MEAN})")
    parser.add_argument("--bright-std", type=float, default=_BRIGHT_STD,
                        help=f"스튜디오 필터: 배경 표준편차 (default: {_BRIGHT_STD})")
    parser.add_argument("--dark-mean", type=float, default=_DARK_MEAN,
                        help=f"저조도 필터: 전체 이미지 평균 밝기 임계값 (default: {_DARK_MEAN})")
    parser.add_argument("--out-dir", type=str, default="_filtered_cigarette",
                        help="필터링된 파일 이동 대상 폴더명 (default: _filtered_cigarette)")
    parser.add_argument("--dry-run", action="store_true",
                        help="이동 없이 필터링 대상 목록만 출력")
    args = parser.parse_args()

    dest_small = STAGING / args.out_dir / "small"
    dest_studio = STAGING / args.out_dir / "studio"
    dest_dark = STAGING / args.out_dir / "dark"

    counts: dict[str, dict[str, int]] = defaultdict(lambda: defaultdict(int))
    removed_paths: set[str] = set()

    for src in SOURCES:
        img_dir = STAGING / src / "images"
        lbl_dir = STAGING / src / "labels"
        if not lbl_dir.exists():
            continue

        for lbl_path in sorted(lbl_dir.glob("*.txt")):
            boxes = _parse_labels(lbl_path)
            if not any(b["cls"] == CIGARETTE_CLS for b in boxes):
                continue  # 담배 레이블 없는 이미지는 skip

            img_path = _find_image(img_dir, lbl_path.stem)
            if img_path is None:
                continue

            rel = f"_staging/{src}/images/{img_path.name}"

            brightness = _brightness(img_path)
            if brightness is not None and brightness < args.dark_mean:
                tag = "dark"
                dest = dest_dark
                if args.dry_run:
                    print(f"[dark  ] {src}/{img_path.name}  mean={brightness:.1f}")
            elif _is_small(boxes, args.min_side):
                tag = "small"
                dest = dest_small
                if args.dry_run:
                    min_s = min(min(b["w"], b["h"]) for b in boxes if b["cls"] == CIGARETTE_CLS)
                    print(f"[small ] {src}/{img_path.name}  min_side={min_s:.4f}")
            elif _is_studio(img_path, boxes, args.bright_mean, args.bright_std):
                tag = "studio"
                dest = dest_studio
                if args.dry_run:
                    print(f"[studio] {src}/{img_path.name}")
            else:
                continue

            counts[src][tag] += 1
            removed_paths.add(rel)
            if not args.dry_run:
                _move_pair(img_path, lbl_path, dest)

    # 요약
    total_small = sum(counts[s]["small"] for s in SOURCES)
    total_studio = sum(counts[s]["studio"] for s in SOURCES)
    total_dark = sum(counts[s]["dark"] for s in SOURCES)
    print("\n=== 필터링 결과 ===")
    for src in SOURCES:
        s, st, dk = counts[src]["small"], counts[src]["studio"], counts[src]["dark"]
        if s or st or dk:
            print(f"  {src:10s}: small={s:4d}, studio={st:4d}, dark={dk:4d}")
    total = total_small + total_studio + total_dark
    print(f"  {'합계':10s}: small={total_small:4d}, studio={total_studio:4d}, dark={total_dark:4d}  (총 {total}개)")

    if args.dry_run:
        print("\n  ※ dry-run 모드: 실제 이동 없음. 확인 후 --dry-run 없이 실행하세요.")
        return

    if removed_paths:
        print("\n=== 매니페스트 업데이트 ===")
        _update_manifests(removed_paths)
        print(f"\n이동 완료: {dest_small.parent}")


if __name__ == "__main__":
    main()
