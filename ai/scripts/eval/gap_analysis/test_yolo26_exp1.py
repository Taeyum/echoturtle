"""
exp1 (yolo26s / imgsz=1280 / unified 10cls) 모델 탐지 테스트

pretrained(COCO), TACO fine-tuned 결과와 비교용.
결과 이미지는 test_output_exp1/ 에 저장.

모델 경로 기본값: ai/runs/exp1_yolo26s_1280/weights/best.pt
GPU 서버에서 best.pt 다운받은 후 실행하거나 --model 로 경로 지정.

실행 예시:
  python test_exp1.py
  python test_exp1.py --model /path/to/best.pt
  python test_exp1.py --conf 0.3
"""

import argparse
from pathlib import Path

import cv2

AI_ROOT = Path(__file__).resolve().parents[3]
DEFAULT_MODEL = AI_ROOT / "runs" / "yolo" / "exp1_yolo26s_1280" / "weights" / "best.pt"
TEST_IMG_DIR = Path(__file__).parent / "test2_img"
OUTPUT_DIR = Path(__file__).parent / "test2_output_exp1"
CONF_THRESHOLD = 0.25

CLASS_NAMES = [
    "cigarette",        # 0
    "bottle_cap",       # 1
    "plastic_bag",      # 2
    "paper",            # 3
    "plastic_bottle",   # 4
    "can",              # 5
    "plastic_container",# 6
    "styrofoam",        # 7
    "glass_bottle",     # 8
    "straw",            # 9
]

KO = {
    "cigarette":         "담배꽁초",
    "bottle_cap":        "병뚜껑",
    "plastic_bag":       "비닐봉투",
    "paper":             "종이",
    "plastic_bottle":    "페트병",
    "can":               "캔",
    "plastic_container": "플라스틱 용기",
    "styrofoam":         "스티로폼",
    "glass_bottle":      "유리병",
    "straw":             "빨대",
}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--model", type=str, default=str(DEFAULT_MODEL),
                        help="모델 가중치 경로 (default: runs/exp1_yolo26s_1280/weights/best.pt)")
    parser.add_argument("--conf", type=float, default=CONF_THRESHOLD,
                        help=f"confidence threshold (default: {CONF_THRESHOLD})")
    args = parser.parse_args()

    model_path = Path(args.model)
    if not model_path.exists():
        raise SystemExit(
            f"모델 없음: {model_path}\n"
            "GPU 서버에서 best.pt 를 다운로드한 뒤 --model 로 경로를 지정하거나\n"
            f"ai/runs/yolo/exp1_yolo26s_1280/weights/best.pt 위치에 놓으세요."
        )

    from ultralytics import YOLO  # noqa: import after path check

    OUTPUT_DIR.mkdir(exist_ok=True)
    print(f"모델 로드: {model_path}")
    model = YOLO(str(model_path))

    image_paths = sorted(TEST_IMG_DIR.glob("*.[jp][pn][g]*"))
    print(f"테스트 이미지: {len(image_paths)}장\n")

    summary: list[tuple[str, list[tuple[str, float]]]] = []

    for img_path in image_paths:
        results = model(str(img_path), conf=args.conf, verbose=False)
        result = results[0]

        detections: list[tuple[str, float]] = []
        if result.boxes is not None and len(result.boxes):
            for box in result.boxes:
                cls_name = CLASS_NAMES[int(box.cls[0])]
                conf = float(box.conf[0])
                detections.append((cls_name, conf))

        summary.append((img_path.name, detections))

        annotated = result.plot()
        cv2.imwrite(str(OUTPUT_DIR / img_path.name), annotated)

    # 결과 출력
    print("=" * 70)
    print("탐지 결과 요약 (exp1: yolo26s / imgsz=1280 / 10cls)")
    print("=" * 70)

    class_counts: dict[str, int] = {}
    for fname, detections in summary:
        if detections:
            det_str = ", ".join(f"{KO[n]}({c:.2f})" for n, c in detections)
        else:
            det_str = "탐지 없음"
        print(f"[{fname:<28}] {det_str}")

        for name, _ in detections:
            class_counts[name] = class_counts.get(name, 0) + 1

    print("\n" + "=" * 70)
    print("클래스별 탐지 횟수")
    print("=" * 70)
    for cls in CLASS_NAMES:
        cnt = class_counts.get(cls, 0)
        bar = "█" * cnt
        print(f"  {KO[cls]:<18} ({cls:<18}) {cnt:3d}회  {bar}")

    print(f"\n결과 이미지: {OUTPUT_DIR}")


if __name__ == "__main__":
    main()
