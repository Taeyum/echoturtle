# Duri 모델/RViz 증빙

## 결론

- 이 폴더는 Duri CAD view, sensor mount 기준, RViz2 URDF/TF 정렬 증빙을 보관한다.
- `2026-05-11` 기준으로 Duri full mesh의 yaw와 z offset을 보정했고, RViz2에서 sensor frame과 mesh 정렬을 확인했다.
- Gazebo Classic spawn 증빙은 sibling 폴더인 `../duri_gazebo/`에 분리한다.

## 파일명 규칙

- `00_duri_onshape_link_mate_connector_reference.png`
  - Onshape link/mate connector 기준 위치 참고 캡처.
- `02_duri_tf_tree_view_frames.pdf`
  - RViz/robot_state_publisher 기준 TF tree PDF.
- `02_duri_tf_tree_view_frames.gv`
  - 위 TF tree의 Graphviz 원본.
- `03_duri_urdf_rviz_mesh_tf_alignment_check.png`
  - RViz2에서 Duri full mesh와 `base_footprint`, `base_link`, sensor frame 정렬을 확인한 캡처.
- `with_sensors/`
  - sensor가 포함된 Duri CAD view 캡처.
- `without_sensors/`
  - sensor가 없는 Duri CAD view 캡처.

## 관련 mesh

- `../duri_visual_mesh.stl`
  - Duri full housing visual mesh.
- `../duri_visual_mesh_without_housing.stl`
  - Duri housing 제거 visual mesh.

런타임 ROS2 패키지에서는 같은 mesh를 `edge/jetson/ros2_ws/src/trashbot_description/meshes/`에서 사용한다.

