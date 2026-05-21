"""
TACO fine-tuned 모델 탐지 테스트

pretrained(COCO) 갭 분석과 동일한 이미지로 비교용.
결과는 test_output_finetuned/ 에 저장.
"""

from pathlib import Path
from ultralytics import YOLO
import cv2

AI_ROOT = Path(__file__).resolve().parents[3]
MODEL_PATH = AI_ROOT / "runs" / "train" / "taco_yolo26m_baseline-2" / "weights" / "best.pt"
TEST_IMG_DIR = Path(__file__).parent / "test_img"
OUTPUT_DIR = Path(__file__).parent / "test_output_finetuned"
CONF_THRESHOLD = 0.25

# 우리 8클래스 (taco.yaml 순서와 동일)
CLASS_NAMES = [
    "cigarette",
    "bottle_cap",
    "plastic_bag_wrapper",
    "paper",
    "bottle",
    "can",
    "cup",
    "plastic_container",
]

KO = {
    "cigarette":           "담배꽁초",
    "bottle_cap":          "병뚜껑",
    "plastic_bag_wrapper": "비닐봉투/포장지",
    "paper":               "종이",
    "bottle":              "페트/유리병",
    "can":                 "캔",
    "cup":                 "컵",
    "plastic_container":   "플라스틱 용기",
}


def main() -> None:
    OUTPUT_DIR.mkdir(exist_ok=True)

    if not MODEL_PATH.exists():
        raise SystemExit(f"모델 없음: {MODEL_PATH}\ntrain_taco.py 를 먼저 실행하세요.")

    print(f"모델 로드: {MODEL_PATH}")
    model = YOLO(str(MODEL_PATH))

    image_paths = sorted(TEST_IMG_DIR.glob("*.[jp][pn][g]*"))
    print(f"테스트 이미지: {len(image_paths)}장\n")

    summary: list[tuple[str, list[tuple[str, float]]]] = []

    for img_path in image_paths:
        results = model(str(img_path), conf=CONF_THRESHOLD, verbose=False)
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

    # ── 결과 출력 ─────────────────────────────────────────────────────────────
    print("=" * 65)
    print("탐지 결과 요약 (TACO fine-tuned yolo26m)")
    print("=" * 65)

    class_counts: dict[str, int] = {}

    for fname, detections in summary:
        if detections:
            det_str = ", ".join(f"{KO[n]}({c:.2f})" for n, c in detections)
        else:
            det_str = "탐지 없음"
        print(f"[{fname:<25}] {det_str}")

        for name, _ in detections:
            class_counts[name] = class_counts.get(name, 0) + 1

    print("\n" + "=" * 65)
    print("클래스별 탐지 횟수")
    print("=" * 65)
    for cls in CLASS_NAMES:
        cnt = class_counts.get(cls, 0)
        bar = "█" * cnt
        print(f"  {KO[cls]:<18} ({cls:<22}) {cnt:3d}회  {bar}")

    print(f"\n결과 이미지: {OUTPUT_DIR}")


if __name__ == "__main__":
    main()
