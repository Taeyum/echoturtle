# 하드웨어

## 결론

- `hardware`는 회로, 기구, BOM, CAD 같은 설계 자산을 두는 폴더다.
- Jetson에서 실제로 읽는 고정 핀/채널 값의 원본은 `hardware`가 아니라 [pins.py](/home/jetson/S14P31C205/edge/jetson/configs/hardware/pins.py) 에 둔다.
- Jetson 운영용 배선 설명 문서는 [wiring.md](/home/jetson/S14P31C205/edge/jetson/docs/hardware/wiring.md) 에서 관리한다.

## 구조

```text
hardware/
  mechanical/
  electrical/
  bom/
  cad/
```

## 메모

- 설계 변경 이력은 가능하면 관련 문서, BOM, CAD 변경과 함께 남긴다.
- 배선 설명을 먼저 수정하지 말고, 핀 변경이 있으면 먼저 `jetson/configs/hardware/pins.py`를 수정한 뒤 문서를 맞춘다.
- URDF/RViz/Gazebo 확인 중 만들어진 CAD/시각 증빙은 [cad/robot_model_exports/README.md](cad/robot_model_exports/README.md)에 요약한다.
