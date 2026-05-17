# Jetson 문서

## 목적

이 디렉터리는 Jetson 운영 문서의 진입점이다. 현재 사용하는 절차서, 노트,
인수인계 문서, 날짜별 작업 기록은 이 아래에 둔다. 캡처 이미지나 벤치마크
로그처럼 큰 증빙 자료는 `jetson/assets/` 아래에 둔다.

## 현재 운영 문서

새로 환경을 확인하거나 작업을 이어갈 때는 아래 문서를 먼저 본다.

- [Jetson 개요](../README.md)
- [ROS2 workspace 설정](../ros2_ws/README.md)
- [Docker 런타임](../docker/README.md)
- [D435i RTAB-Map VSLAM 매뉴얼](guides/33_D435i_RTABMap_VSLAM_Manual.md)
- [Jetson 카메라 publish + 노트북 RTAB-Map](guides/34_Jetson_Docker_Camera_to_Laptop_RTABMap_Guide.md)
- [D435i ROS2 토픽 파이프라인](guides/29_D435i_ROS2_Topic_Pipeline_Guide.md)
- [Mari URDF/RViz 가이드](guides/28_Jetson_Trashbot_URDF_RViz_Guide.md)
- [Mari Gazebo 실행 가이드](modeling/Mari_Gazebo_Run_Guide.md)
- [Duri Nav2 적용 분석](navigation/Duri_Nav2_Mari_Baseline_Transfer_Analysis.md)
- [Duri Nav2 Gazebo bringup](navigation/Duri_Nav2_Gazebo_Bringup_Guide.md)
- [Duri 실환경 Nav2 goal 주행](navigation/Duri_Real_Nav2_Goal_Drive_Guide.md)
- [Duri 원격 teleop 및 센서 모니터링](navigation/Duri_Remote_Teleop_Sensor_Monitoring_Guide.md)
- [Gazebo 25deg RTAB-Map 멀티세션](guides/37_Gazebo_25deg_RTABMap_Multisession_Guide.md)
- [Jetson AI 문서](ai/README.md)

## 하드웨어와 배선

- [배선](hardware/wiring.md)
- [gpsd 설정](hardware/gpsd_setup.md)

## 모델링

- [Mari URDF/Xacro 준비 체크리스트](modeling/Mari_URDF_Xacro_Preparation_Checklist.md)
- [Mari Gazebo 실행 가이드](modeling/Mari_Gazebo_Run_Guide.md)
- [Mari Gazebo baseline이 필요한 이유](modeling/Why_Mari_Gazebo_Baseline_Is_Needed.md)

## 자율주행 / Nav2

- [Duri Nav2 Mari 기준선 적용 분석](navigation/Duri_Nav2_Mari_Baseline_Transfer_Analysis.md)
- [Duri Nav2 Gazebo bringup 가이드](navigation/Duri_Nav2_Gazebo_Bringup_Guide.md)
- [Duri 실환경 Nav2 goal 주행 가이드](navigation/Duri_Real_Nav2_Goal_Drive_Guide.md)
- [Duri 원격 teleop 및 센서 모니터링 가이드](navigation/Duri_Remote_Teleop_Sensor_Monitoring_Guide.md)

## MQTT / 백엔드 연동

- [MQTT 문서](mqtt/README.md)
- [Phase 1 MQTT Bridge 패키지 골격](mqtt/phase1_mqtt_bridge_package_skeleton.md)

## AI / Perception

- [Jetson AI 문서](ai/README.md)
- [AI Pipeline Launch 가이드](ai/AI_Pipeline_Launch_Guide.md)
- [Duri Nav2 + AI + MQTT 통합 가이드](ai/Duri_Nav2_AI_MQTT_Integration_Guide.md)
- [VSLAM/Detection stream 분리 가이드](ai/VSLAM_Detection_Stream_Split_Guide.md)
- [Trash Task Coordinator 설계](ai/Trash_Task_Coordinator_Design.md)

## 기록과 문제 노트

- [환경 기록](notes/environment/2026-04-17_Jetson_System_Inventory.md)
- [D435i IMU HID 실패](notes/troubleshooting/2026-04-17_D435i_IMU_HID_Failure.md)
- [RTAB-Map Viz XCB display 오류](notes/troubleshooting/2026-04-17_RTABMap_Viz_XCB_Display_Error.md)
- [2026-04-17 작업 기록](daily/2026-04-17/README.md)

## 퇴역 문서

오래된 개요 문서는 별도 활성 문서로 유지하지 않고 아래 문서로 대체한다.

- `D435i_Quickstart.md`
  - [D435i ROS2 토픽 파이프라인](guides/29_D435i_ROS2_Topic_Pipeline_Guide.md)
    또는 [D435i native bring-up](guides/02_Jetson_D435i_Native_Bringup_Guide.md)을 본다.
- `Jetson_Docker_Adoption_Guide.md`
  - [Docker README](../docker/README.md)와
    [Docker enablement 가이드](guides/08_Jetson_Docker_Enablement_Guide.md)를 본다.
- `Jetson_ROS2_D435i_RTABMap_Guide.md`
  - [D435i RTAB-Map VSLAM 매뉴얼](guides/33_D435i_RTABMap_VSLAM_Manual.md)과
    [카메라 publish + 노트북 RTAB-Map 가이드](guides/34_Jetson_Docker_Camera_to_Laptop_RTABMap_Guide.md)를 본다.
