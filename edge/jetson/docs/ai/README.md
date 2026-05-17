# Jetson AI 문서

Jetson에서 실행하는 AI perception pipeline, RealSense/YOLO 설정, VSLAM과 탐지 stream 분리 설계를 정리한다.

## 문서 목록

| 문서 | 내용 |
|---|---|
| [AI Pipeline Launch Guide](AI_Pipeline_Launch_Guide.md) | `ai_pipeline.launch.py` 실행 방법과 주요 launch argument |
| [Duri Nav2 AI MQTT Integration Guide](Duri_Nav2_AI_MQTT_Integration_Guide.md) | Duri 실물 Nav2 bringup 위에 AI 탐지와 MQTT 보고를 붙이는 통합 실행 절차 |
| [VSLAM Detection Stream Split Guide](VSLAM_Detection_Stream_Split_Guide.md) | RealSense 한 대를 VSLAM용 480 stream과 detection용 high-res stream으로 나누는 설계 |
| [Trash Task Coordinator Design](Trash_Task_Coordinator_Design.md) | 쓰레기 발견 순서 기반 두리/마리 작업 queue 분배와 Nav2/MQTT 상태 보고 설계 |
