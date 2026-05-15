"""
d2 exp1 (yolo26s / imgsz=1280 / unified 10cls) model smoke test.

Input images:
  ai/scripts/eval/gap_analysis/test2_img/

Default model:
  ai/runs/d2_exp1_yolo26s_1280/weights/best.pt

Output images:
  ai/scripts/eval/gap_analysis/test2_output_d2_exp1/

Run:
  python ai/scripts/eval/gap_analysis/test_yolo26_d2_exp1.py
  python ai/scripts/eval/gap_analysis/test_yolo26_d2_exp1.py --conf 0.382
  python ai/scripts/eval/gap_analysis/test_yolo26_d2_exp1.py --imgsz 1280
"""

from __future__ import annotations

import argparse
from pathlib import Path

import cv2


AI_ROOT = Path(__file__).resolve().parents[3]
DEFAULT_MODEL = AI_ROOT / "runs" / "d2_exp1_yolo26s_1280" / "weights" / "best.pt"
DEFAULT_TEST_IMG_DIR = Path(__file__).parent / "test2_img"
DEFAULT_OUTPUT_DIR = Path(__file__).parent / "test2_output_d2_exp1"
CONF_THRESHOLD = 0.25

CLASS_NAMES = [
    "cigarette",
    "bottle_cap",
    "plastic_bag",
    "paper",
    "plastic_bottle",
    "can",
    "plastic_container",
    "styrofoam",
    "glass_bottle",
    "straw",
]

KO = {
    "cigarette": "담배꽁초",
    "bottle_cap": "병뚜껑",
    "plastic_bag": "비닐봉투",
    "paper": "종이",
    "plastic_bottle": "페트병",
    "can": "캔",
    "plastic_container": "플라스틱 용기",
    "styrofoam": "스티로폼",
    "glass_bottle": "유리병",
    "straw": "빨대",
}

IMAGE_EXTENSIONS = {".jpg", ".jpeg", ".png"}


def iter_images(directory: Path) -> list[Path]:
    return sorted(
        path
        for path in directory.iterdir()
        if path.is_file() and path.suffix.lower() in IMAGE_EXTENSIONS
    )


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--model",
        type=Path,
        default=DEFAULT_MODEL,
        help=f"model weights path (default: {DEFAULT_MODEL})",
    )
    parser.add_argument(
        "--img-dir",
        type=Path,
        default=DEFAULT_TEST_IMG_DIR,
        help=f"test image directory (default: {DEFAULT_TEST_IMG_DIR})",
    )
    parser.add_argument(
        "--output-dir",
        type=Path,
        default=DEFAULT_OUTPUT_DIR,
        help=f"annotated output directory (default: {DEFAULT_OUTPUT_DIR})",
    )
    parser.add_argument(
        "--conf",
        type=float,
        default=CONF_THRESHOLD,
        help=f"confidence threshold (default: {CONF_THRESHOLD})",
    )
    parser.add_argument(
        "--imgsz",
        type=int,
        default=None,
        help="inference image size. If omitted, Ultralytics default is used.",
    )
    args = parser.parse_args()

    if not args.model.exists():
        raise SystemExit(f"model not found: {args.model}")
    if not args.img_dir.exists():
        raise SystemExit(f"image directory not found: {args.img_dir}")

    from ultralytics import YOLO

    args.output_dir.mkdir(parents=True, exist_ok=True)

    print(f"model: {args.model}")
    print(f"images: {args.img_dir}")
    print(f"output: {args.output_dir}")
    print(f"conf: {args.conf}")
    print(f"imgsz: {args.imgsz if args.imgsz else 'ultralytics default'}")

    model = YOLO(str(args.model))
    image_paths = iter_images(args.img_dir)
    print(f"test images: {len(image_paths)}\n")

    summary: list[tuple[str, list[tuple[str, float]]]] = []

    for img_path in image_paths:
        predict_kwargs = {"conf": args.conf, "verbose": False}
        if args.imgsz:
            predict_kwargs["imgsz"] = args.imgsz
        results = model(str(img_path), **predict_kwargs)
        result = results[0]

        detections: list[tuple[str, float]] = []
        if result.boxes is not None and len(result.boxes):
            for box in result.boxes:
                class_index = int(box.cls[0])
                if 0 <= class_index < len(CLASS_NAMES):
                    cls_name = CLASS_NAMES[class_index]
                else:
                    cls_name = model.names.get(class_index, str(class_index))
                conf = float(box.conf[0])
                detections.append((cls_name, conf))

        summary.append((img_path.name, detections))
        annotated = result.plot()
        cv2.imwrite(str(args.output_dir / img_path.name), annotated)

    print("=" * 72)
    print("detection summary (d2_exp1_yolo26s_1280 / test2_img)")
    print("=" * 72)

    class_counts: dict[str, int] = {}
    for filename, detections in summary:
        if detections:
            det_str = ", ".join(
                f"{KO.get(name, name)}({confidence:.2f})"
                for name, confidence in detections
            )
        else:
            det_str = "no detection"
        print(f"[{filename:<32}] {det_str}")

        for name, _ in detections:
            class_counts[name] = class_counts.get(name, 0) + 1

    print("\n" + "=" * 72)
    print("class counts")
    print("=" * 72)
    for cls in CLASS_NAMES:
        count = class_counts.get(cls, 0)
        bar = "#" * count
        print(f"  {KO[cls]:<16} ({cls:<18}) {count:3d}  {bar}")

    print(f"\nannotated images: {args.output_dir}")


if __name__ == "__main__":
    main()
