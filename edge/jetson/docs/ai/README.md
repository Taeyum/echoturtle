# Jetson AI 문서

Jetson에서 실행하는 AI perception pipeline, RealSense/YOLO 설정, VSLAM과 탐지 stream 분리 설계를 정리한다.

## 문서 목록

| 문서 | 내용 |
|---|---|
| [AI Pipeline Launch Guide](AI_Pipeline_Launch_Guide.md) | `ai_pipeline.launch.py` 실행 방법과 주요 launch argument |
| [VSLAM Detection Stream Split Guide](VSLAM_Detection_Stream_Split_Guide.md) | RealSense 한 대를 VSLAM용 480 stream과 detection용 high-res stream으로 나누는 설계 |
| [Trash Task Coordinator Design](Trash_Task_Coordinator_Design.md) | 쓰레기 발견 순서 기반 두리/마리 작업 queue 분배와 Nav2/MQTT 상태 보고 설계 |
| [Phase 5.2 Trash Snapshot Capture Design](phase5_2_Trash_Snapshot_Capture_Design.md) | 확정 쓰레기 사진 업로드 전 단계인 snapshot capture 전체 로드맵 |
| [Phase 5.2A Snapshot Recorder](phase5_2A_Snapshot_Recorder.md) | `/confirmed_trash` 기반 3-frame snapshot recorder 구현과 테스트 |
| [Phase 5.2B Detection-aware Snapshot Selector](phase5_2B_Detection_Aware_Snapshot_Selector.md) | `/detected_objects_map` 기반 detection-aware frame 선택 고도화 계획 |
| [Phase 5.2C Service Crop and Debug Annotated Snapshot](phase5_2C_Service_Crop_Debug_Annotated.md) | 서비스용 crop 이미지와 검수용 annotated crop 이미지 생성 |
| [Jetson AI Runtime Troubleshooting](Jetson_AI_Runtime_Troubleshooting.md) | Jetson PyTorch/cuDSS/Ultralytics/cv_bridge 런타임 문제 해결 |
