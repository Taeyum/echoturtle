"""
TACO 데이터셋 다운로드 스크립트

data/raw/taco/ 아래에 다음을 받음:
  - annotations.json (COCO 포맷, ~5 MB)
  - data/batch_1 ~ batch_15/*.jpg (~1,500장, ~2-3 GB)

Flickr 원본 URL에서 다운로드 (TACO 공식 download.py와 동일 방식).
일부 이미지는 Flickr 원본이 삭제되어 404가 날 수 있음.
"""

import json
import urllib.request
import urllib.error
from pathlib import Path
from tqdm import tqdm

ROOT = Path(__file__).resolve().parents[2]
DATA_DIR = ROOT / "data" / "raw" / "taco"
ANNOTATIONS_URL = "https://raw.githubusercontent.com/pedropro/TACO/master/data/annotations.json"
ANNOTATIONS_PATH = DATA_DIR / "annotations.json"
IMAGE_DIR = DATA_DIR / "data"

TIMEOUT = 30  # 초


def download(url: str, dest: Path) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    req = urllib.request.Request(url, headers={"User-Agent": "turtle-ai/1.0"})
    with urllib.request.urlopen(req, timeout=TIMEOUT) as resp, open(dest, "wb") as f:
        f.write(resp.read())


def main() -> None:
    DATA_DIR.mkdir(parents=True, exist_ok=True)

    if not ANNOTATIONS_PATH.exists():
        print("annotations.json 다운로드")
        download(ANNOTATIONS_URL, ANNOTATIONS_PATH)
    else:
        print(f"annotations.json 이미 존재: {ANNOTATIONS_PATH}")

    with open(ANNOTATIONS_PATH, "r", encoding="utf-8") as f:
        coco = json.load(f)

    images = coco["images"]
    print(f"총 {len(images)}장 이미지 다운로드 시작\n")

    downloaded = 0
    skipped = 0
    failed: list[tuple[str, str]] = []

    for img in tqdm(images, desc="이미지"):
        dest = IMAGE_DIR / img["file_name"]
        if dest.exists() and dest.stat().st_size > 0:
            skipped += 1
            continue

        url = img.get("flickr_url") or img.get("flickr_640_url")
        if not url:
            failed.append((img["file_name"], "URL 없음"))
            continue

        try:
            download(url, dest)
            downloaded += 1
        except (urllib.error.URLError, urllib.error.HTTPError, TimeoutError) as e:
            failed.append((img["file_name"], str(e)))

    print(f"\n완료: 신규 {downloaded}장 / 건너뜀 {skipped}장 / 실패 {len(failed)}장")
    if failed:
        print("\n실패 샘플 (상위 10개):")
        for name, err in failed[:10]:
            print(f"  {name}: {err}")


if __name__ == "__main__":
    main()
