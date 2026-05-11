# Duri URDF/Gazebo 인수인계

## 결론

- Duri URDF/Xacro는 RViz2에서 full mesh와 sensor TF 정렬을 확인했다.
- Gazebo Classic에서는 full housing mesh와 without housing mesh 모두 spawn 확인을 마쳤다.
- 현재 기본 visual은 without housing STL로 통일한다.
- 검증 증빙은 `edge/hardware/cad/robot_model_exports/duri_view/`와 `edge/hardware/cad/robot_model_exports/duri_gazebo/`에 보관한다.

## 현재 상태

- `trashbot_description/urdf/duri.urdf.xacro`
  - `use_mesh_visual`, `mesh_file`, `frame_prefix`, `topic_prefix` 인자를 사용한다.
  - full mesh yaw 보정은 `chassis_mesh_yaw=${pi / 2.0}` 기준이다.
  - mesh z offset은 `chassis_mesh_z=0.0` 기준이다.
- `trashbot_description/meshes/`
  - `duri_visual_mesh.stl`
  - `duri_visual_mesh_without_housing.stl` 기본값
- `trashbot_description/launch/`
  - `gazebo_duri.launch.py`
  - `gazebo_duri_realsense_light.launch.py`
  - `gazebo_mari_duri_realsense_light.launch.py`
- `trashbot_description/worlds/`
  - `duri_empty.world`
  - `duri_camera_test.world`

## 증빙 위치

- 모델/RViz 증빙:
  - `edge/hardware/cad/robot_model_exports/duri_view/README.md`
  - `edge/hardware/cad/robot_model_exports/duri_view/03_duri_urdf_rviz_mesh_tf_alignment_check.png`
  - `edge/hardware/cad/robot_model_exports/duri_view/02_duri_tf_tree_view_frames.pdf`
- Gazebo 증빙:
  - `edge/hardware/cad/robot_model_exports/duri_gazebo/README.md`
  - `edge/hardware/cad/robot_model_exports/duri_gazebo/04_duri_gazebo_full_housing_spawn_check.png`
  - `edge/hardware/cad/robot_model_exports/duri_gazebo/05_duri_gazebo_without_housing_spawn_check.png`
  - `edge/hardware/cad/robot_model_exports/duri_gazebo/06_duri_ros2_topic_list_gazebo_spawn_check.txt`
  - `edge/hardware/cad/robot_model_exports/duri_gazebo/07_duri_tf_tree_gazebo_spawn_check.pdf`

## 재실행 문서

- [Duri_Gazebo_Run_Guide.md](../modeling/Duri_Gazebo_Run_Guide.md)

## 다음 작업

1. Duri `/cmd_vel` 직진/회전 smoke test를 Mari 기준 속도인 `linear.x=0.12`, `angular.z=0.5`로 실행한다.
2. Mari/Duri 동시 spawn launch에서 topic namespace와 TF prefix를 최종 확인한다.
3. 현재 브랜치가 RTAB-Map 멀티세션 브랜치이므로, Duri 모델링/Gazebo 작업용 Jira/브랜치로 변경 범위를 분리한다.
4. 분리된 브랜치에서 build, xacro, Gazebo spawn 검증 결과를 MR 설명에 반영한다.
