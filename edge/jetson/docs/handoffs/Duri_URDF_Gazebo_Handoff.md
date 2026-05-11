# Duri URDF/Gazebo 인수인계

## 결론

- Duri URDF/Xacro는 RViz2에서 full mesh와 sensor TF 정렬을 확인했다.
- Gazebo Classic에서는 full housing mesh와 without housing mesh 모두 spawn 확인을 마쳤다.
- 현재 기본 visual은 without housing STL로 통일한다.
- Duri 단독 `/cmd_vel` smoke test와 Mari/Duri 동시 spawn topic/TF 분리 검증을 마쳤다.
- 검증 증빙은 `edge/hardware/cad/robot_model_exports/duri_view/`, `edge/hardware/cad/robot_model_exports/duri_gazebo/`, `edge/hardware/cad/robot_model_exports/mari_duri_gazebo/`에 보관한다.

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
- Mari/Duri 동시 Gazebo 증빙:
  - `edge/hardware/cad/robot_model_exports/mari_duri_gazebo/README.md`
  - `edge/hardware/cad/robot_model_exports/mari_duri_gazebo/01_mari_duri_topic_list_multi_gazebo.txt`
  - `edge/hardware/cad/robot_model_exports/mari_duri_gazebo/05_mari_duri_tf_tree_multi_gazebo.pdf`
  - `edge/hardware/cad/robot_model_exports/mari_duri_gazebo/06_mari_cmd_vel_only_odom_separation.txt`
  - `edge/hardware/cad/robot_model_exports/mari_duri_gazebo/07_duri_cmd_vel_only_odom_separation.txt`

## 재실행 문서

- [Duri_Gazebo_Run_Guide.md](../modeling/Duri_Gazebo_Run_Guide.md)
- [Mari_Duri_Multi_Gazebo_Run_Guide.md](../modeling/Mari_Duri_Multi_Gazebo_Run_Guide.md)

## 다음 작업

1. Mari/Duri 동시 Gazebo 결과를 `S14P31C205-1001` MR 설명에 반영한다.
2. 필요하면 GUI 모드로 같은 launch를 실행해 두 로봇의 실제 spawn 위치를 캡처한다.
3. Nav2나 RTAB-Map을 붙이기 전에는 두 TF tree가 공통 `map`/`world` frame을 공유해야 하는지 별도 설계로 결정한다.
