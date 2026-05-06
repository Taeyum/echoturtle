"""
RealSense D435i + YOLO exp1 실시간 추론 스크립트

사전 준비:
  pip install pyrealsense2 ultralytics opencv-python

실행:
  python realsense_infer.py
  python realsense_infer.py --model /path/to/best.pt
  python realsense_infer.py --imgsz 640   # 빠른 추론 (기본값)
  python realsense_infer.py --imgsz 1280  # 학습 해상도와 동일

키 조작:
  q : 종료
  v : 녹화 시작/중지 (captures/rec_YYYYMMDD_HHMMSS.mp4)
  s : 현재 프레임 캡처 저장
  d : 깊이 맵 표시 토글
"""

import argparse
import time
from datetime import datetime
from pathlib import Path

import cv2
import numpy as np

AI_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_MODEL = AI_ROOT / "runs" / "yolo" / "exp1_yolo26s_1280" / "weights" / "best.pt"
CAPTURE_DIR = Path(__file__).parent / "captures"

CLASS_NAMES = [
    "cigarette", "bottle_cap", "plastic_bag", "paper",
    "plastic_bottle", "can", "plastic_container",
    "styrofoam", "glass_bottle", "straw",
]
KO = {
    "cigarette": "담배꽁초", "bottle_cap": "병뚜껑", "plastic_bag": "비닐봉투",
    "paper": "종이", "plastic_bottle": "페트병", "can": "캔",
    "plastic_container": "플라스틱용기", "styrofoam": "스티로폼",
    "glass_bottle": "유리병", "straw": "빨대",
}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--model", type=str, default=str(DEFAULT_MODEL))
    parser.add_argument("--imgsz", type=int, default=640,
                        help="추론 해상도 (default: 640, 빠름 / 1280: 학습과 동일)")
    parser.add_argument("--conf", type=float, default=0.25)
    parser.add_argument("--device", type=str, default="cuda",
                        help="추론 디바이스 (default: cuda / cpu)")
    args = parser.parse_args()

    model_path = Path(args.model)
    if not model_path.exists():
        raise SystemExit(f"모델 없음: {model_path}")

    try:
        import pyrealsense2 as rs
    except ImportError:
        raise SystemExit("pyrealsense2 미설치: pip install pyrealsense2")

    from ultralytics import YOLO
    model = YOLO(str(model_path))
    model.to(args.device)
    print(f"모델 로드 완료: {model_path.name}  device={args.device}  imgsz={args.imgsz}  conf={args.conf}")

    # RealSense 파이프라인 초기화
    pipeline = rs.pipeline()
    config = rs.config()
    config.enable_stream(rs.stream.color, 1280, 720, rs.format.bgr8, 30)
    config.enable_stream(rs.stream.depth, 1280, 720, rs.format.z16, 30)
    pipeline.start(config)

    align = rs.align(rs.stream.color)  # depth → color 좌표계로 정렬

    CAPTURE_DIR.mkdir(exist_ok=True)
    show_depth = False
    fps_history: list[float] = []
    video_writer: cv2.VideoWriter | None = None

    print("스트리밍 시작 | q: 종료 | v: 녹화 시작/중지 | s: 캡처 저장 | d: 깊이 맵 토글")

    try:
        while True:
            t0 = time.perf_counter()

            frames = pipeline.wait_for_frames()
            aligned = align.process(frames)

            color_frame = aligned.get_color_frame()
            depth_frame = aligned.get_depth_frame()
            if not color_frame or not depth_frame:
                continue

            color_img = np.asanyarray(color_frame.get_data())  # BGR, 1280×720

            # YOLO 추론
            results = model(color_img, imgsz=args.imgsz, conf=args.conf, verbose=False)
            annotated = results[0].plot()

            # FPS 계산
            elapsed = time.perf_counter() - t0
            fps_history.append(1.0 / elapsed)
            if len(fps_history) > 30:
                fps_history.pop(0)
            fps = sum(fps_history) / len(fps_history)
            cv2.putText(annotated, f"FPS: {fps:.1f}", (10, 30),
                        cv2.FONT_HERSHEY_SIMPLEX, 1.0, (0, 255, 0), 2)

            if show_depth:
                depth_img = np.asanyarray(depth_frame.get_data())
                depth_colormap = cv2.applyColorMap(
                    cv2.convertScaleAbs(depth_img, alpha=0.03), cv2.COLORMAP_JET
                )
                display = np.hstack([annotated, depth_colormap])
            else:
                display = annotated

            # 녹화 중이면 프레임 기록 + 빨간 REC 표시
            if video_writer is not None:
                video_writer.write(display)
                cv2.circle(display, (display.shape[1] - 30, 30), 10, (0, 0, 255), -1)
                cv2.putText(display, "REC", (display.shape[1] - 60, 38),
                            cv2.FONT_HERSHEY_SIMPLEX, 0.6, (0, 0, 255), 2)

            cv2.imshow("YOLO exp1 | RealSense D435i", display)

            key = cv2.waitKey(1) & 0xFF
            if key == ord("q"):
                break
            elif key == ord("v"):
                if video_writer is None:
                    ts = datetime.now().strftime("%Y%m%d_%H%M%S")
                    h, w = display.shape[:2]
                    save_path = CAPTURE_DIR / f"rec_{ts}.mp4"
                    video_writer = cv2.VideoWriter(
                        str(save_path),
                        cv2.VideoWriter_fourcc(*"mp4v"),
                        30,
                        (w, h),
                    )
                    print(f"녹화 시작: {save_path}")
                else:
                    video_writer.release()
                    video_writer = None
                    print("녹화 중지")
            elif key == ord("s"):
                ts = datetime.now().strftime("%Y%m%d_%H%M%S")
                save_path = CAPTURE_DIR / f"capture_{ts}.jpg"
                cv2.imwrite(str(save_path), annotated)
                print(f"저장: {save_path}")
            elif key == ord("d"):
                show_depth = not show_depth
                print(f"깊이 맵: {'ON' if show_depth else 'OFF'}")

    finally:
        if video_writer is not None:
            video_writer.release()
        pipeline.stop()
        cv2.destroyAllWindows()


if __name__ == "__main__":
    main()
