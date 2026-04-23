"""
YOLO pretrained (COCO) 모델로 쓰레기 이미지 탐지 테스트
우리 9클래스 vs COCO 클래스 갭 분석용

yolo26m.pt 는 ultralytics 가 자동 다운로드(models/pretrained/ 에 없으면)
"""

from pathlib import Path
from ultralytics import YOLO
import cv2

# ── 설정 ──────────────────────────────────────────────────────────────────────
# 프로젝트 루트(ai/) 기준 models/pretrained/ 에 보관된 가중치 사용
MODEL_PATH = Path(__file__).resolve().parents[3] / "models" / "pretrained" / "yolo26m.pt"
TEST_IMG_DIR = Path(__file__).parent / "test_img"
OUTPUT_DIR = Path(__file__).parent / "test_output"
CONF_THRESHOLD = 0.25

# 우리 9클래스 → COCO 매핑 (탐지 기대 여부 표시용)
OUR_CLASSES = {
    "페트병":       ["bottle"],
    "캔":           [],                      # COCO에 없음 (완전 미탐지)
    "종이컵":       ["cup"],
    "테이크아웃컵": [],                      # COCO에 없음 (cup/bottle로 불안정하게 혼용됨)
    "담배꽁초":     [],                      # COCO에 없음
    "병뚜껑":       [],                      # COCO에 없음
    "빨대":         [],                      # COCO에 없음
    "과자봉지조각": [],                      # COCO에 없음
    "강아지똥":     [],                      # COCO에 없음
}

COCO_MAPPABLE = {cls for clslist in OUR_CLASSES.values() for cls in clslist}

# ── 실행 ──────────────────────────────────────────────────────────────────────
def main():
    OUTPUT_DIR.mkdir(exist_ok=True)

    print(f"모델 로드: {MODEL_PATH}")
    model = YOLO(str(MODEL_PATH))

    image_paths = sorted(TEST_IMG_DIR.glob("*.[jp][pn][g]*"))
    print(f"테스트 이미지: {len(image_paths)}장\n")

    summary = []  # (파일명, [(class_name, conf), ...])

    for img_path in image_paths:
        results = model(str(img_path), conf=CONF_THRESHOLD, verbose=False)
        result = results[0]

        detections = []
        if result.boxes is not None and len(result.boxes):
            for box in result.boxes:
                class_id = int(box.cls[0])
                class_name = model.names[class_id]
                conf = float(box.conf[0])
                detections.append((class_name, conf))

        summary.append((img_path.name, detections))

        # 결과 이미지 저장
        annotated = result.plot()
        cv2.imwrite(str(OUTPUT_DIR / img_path.name), annotated)

    # ── 콘솔 요약 출력 ──────────────────────────────────────────────────────
    print("=" * 60)
    print("탐지 결과 요약")
    print("=" * 60)

    detected_coco_classes: dict[str, int] = {}

    for fname, detections in summary:
        if detections:
            det_str = ", ".join(
                f"{name}({conf:.2f})" + (" ✓" if name in COCO_MAPPABLE else "")
                for name, conf in detections
            )
        else:
            det_str = "탐지 없음"

        print(f"[{fname:<25}] {det_str}")

        for name, _ in detections:
            detected_coco_classes[name] = detected_coco_classes.get(name, 0) + 1

    # ── 갭 분석 ─────────────────────────────────────────────────────────────
    print("\n" + "=" * 60)
    print("우리 9클래스 갭 분석")
    print("=" * 60)
    print(f"{'우리 클래스':<14} {'COCO 매핑':<15} {'COCO 탐지 여부'}")
    print("-" * 50)
    for our_cls, coco_list in OUR_CLASSES.items():
        coco_str = ", ".join(coco_list) if coco_list else "없음"
        detected = any(c in detected_coco_classes for c in coco_list)
        status = f"탐지됨 ({detected_coco_classes.get(coco_list[0], 0)}회)" if detected else "미탐지"
        print(f"{our_cls:<14} {coco_str:<15} {status}")

    print("\n" + "=" * 60)
    print(f"COCO 모델이 탐지한 전체 클래스:")
    for cls, cnt in sorted(detected_coco_classes.items(), key=lambda x: -x[1]):
        print(f"  {cls}: {cnt}회")

    print(f"\n결과 이미지 저장 위치: {OUTPUT_DIR}")


if __name__ == "__main__":
    main()
