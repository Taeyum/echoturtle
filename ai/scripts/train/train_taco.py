"""
TACO 데이터셋 YOLO 학습 스크립트

실행:
    python ai/scripts/train/train_taco.py                       # 기본값 (yolo26n, 50 epochs)
    python ai/scripts/train/train_taco.py --model yolo26m.pt    # medium 모델
    python ai/scripts/train/train_taco.py --epochs 100 --batch 8

프로젝트 ai/ 경로는 이 파일 위치 기준으로 자동 계산해서 ultralytics 에 주입하므로
팀원별 로컬 경로 차이에 영향 안 받음.
"""

import argparse
import os
import urllib.request
from pathlib import Path

import yaml
from ultralytics import YOLO

AI_ROOT = Path(__file__).resolve().parents[2]  # ai/scripts/train/ → ai/
DATA_YAML = AI_ROOT / "configs" / "dataset" / "taco.yaml"
PROCESSED_DIR = AI_ROOT / "data" / "processed"
PRETRAINED_DIR = AI_ROOT / "models" / "pretrained"
RUNS_DIR = AI_ROOT / "runs"
ULTRALYTICS_RELEASE_BASE = "https://github.com/ultralytics/assets/releases/download/v8.4.0/"


def resolve_data_yaml() -> Path:
    """taco.yaml 의 상대 `path` 를 프로젝트 절대경로로 리졸브해 별도 yaml 로 저장.

    ultralytics 는 yaml 의 `path` 가 상대경로이면 글로벌 `datasets_dir` 기준으로 해석하는데,
    런타임에 `settings.update()` 로 디렉토리를 바꿔도 이미 import 된 모듈에는 반영되지 않는다.
    → 절대경로가 박힌 yaml 을 따로 만들어 전달.
    """
    with open(DATA_YAML, encoding="utf-8") as f:
        cfg = yaml.safe_load(f)
    cfg["path"] = str(PROCESSED_DIR)

    resolved = RUNS_DIR / "_taco_resolved.yaml"
    resolved.parent.mkdir(parents=True, exist_ok=True)
    with open(resolved, "w", encoding="utf-8") as f:
        yaml.safe_dump(cfg, f, allow_unicode=True, sort_keys=False)
    return resolved


def ensure_pretrained(model_name: str) -> Path:
    """pretrained 모델을 ai/models/pretrained/ 에 보장.

    로컬에 이미 있으면 그대로 사용, 없으면 ultralytics 공식 릴리즈에서 다운로드.
    ultralytics 기본 동작(CWD 에 다운로드)이 프로젝트 루트를 오염시키는 걸 방지.
    """
    target = PRETRAINED_DIR / model_name
    if target.exists():
        return target

    PRETRAINED_DIR.mkdir(parents=True, exist_ok=True)
    url = ULTRALYTICS_RELEASE_BASE + model_name
    print(f"[download] {url}")
    print(f"           → {target}")
    urllib.request.urlretrieve(url, target)
    return target


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="TACO YOLO fine-tuning")
    parser.add_argument("--model",   default="yolo26n.pt", help="pretrained 모델 (yolo26n/m/l/x.pt)")
    parser.add_argument("--epochs",  type=int, default=50)
    parser.add_argument("--imgsz",   type=int, default=640)
    parser.add_argument("--batch",   type=int, default=16, help="RTX 4050 6GB 기준 16, OOM 시 8")
    parser.add_argument("--workers", type=int, default=4)
    parser.add_argument("--cache",   default="ram",  help="ram / disk / False")
    parser.add_argument("--name",    default=None,   help="실험 이름 (기본: taco_<model>_baseline)")
    return parser.parse_args()


def main() -> None:
    args = parse_args()

    model_stem = Path(args.model).stem
    run_name = args.name or f"taco_{model_stem}_baseline"
    model_path = ensure_pretrained(args.model)
    data_yaml = resolve_data_yaml()
    project_dir = RUNS_DIR / "train"

    print(f"\n[setup]  AI_ROOT = {AI_ROOT}")
    print(f"[setup]  data = {data_yaml}")
    print(f"[train]  model={model_path.relative_to(AI_ROOT)}  epochs={args.epochs}  batch={args.batch}")
    print(f"[train]  name={run_name}\n")

    # ultralytics 의 AMP 체크 등 내부 로직은 CWD 기준으로 가중치를 다운로드하므로,
    # 학습 직전에 CWD 를 pretrained/ 로 옮겨서 프로젝트 루트 오염을 방지.
    # data / project 는 이미 절대경로라 영향 없음.
    os.chdir(PRETRAINED_DIR)

    model = YOLO(str(model_path))
    model.train(
        data=str(data_yaml),
        epochs=args.epochs,
        imgsz=args.imgsz,
        batch=args.batch,
        workers=args.workers,
        cache=args.cache,
        project=str(project_dir),
        name=run_name,
    )


if __name__ == "__main__":
    main()
