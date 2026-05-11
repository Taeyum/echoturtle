# Duri Gazebo 증빙

## 결론

- 이 폴더는 Duri 모델을 Gazebo Classic에서 spawn한 증빙 자료를 보관한다.
- `2026-05-11` 기준으로 full housing mesh와 without housing mesh 모두 Gazebo GUI에서 표시되는 것을 확인했다.
- 같은 실행 상태에서 ROS2 topic 목록과 TF tree도 저장했다.

## 파일명 규칙

- `04_duri_gazebo_full_housing_spawn_check.png`
  - `duri_visual_mesh.stl` 기준 full housing mesh Gazebo spawn 캡처.
- `05_duri_gazebo_without_housing_spawn_check.png`
  - `duri_visual_mesh_without_housing.stl` 기준 housing 제거 mesh Gazebo spawn 캡처.
- `06_duri_ros2_topic_list_gazebo_spawn_check.txt`
  - Gazebo spawn 상태에서 `ros2 topic list -t`로 저장한 topic 목록.
- `07_duri_tf_tree_gazebo_spawn_check.pdf`
  - Gazebo spawn 상태에서 `tf2_tools view_frames`로 저장한 TF tree.
- `07_duri_tf_tree_gazebo_spawn_check.gv`
  - 위 TF tree의 Graphviz 원본.
- `raw_tf_frames/`
  - `ros2_ws` 루트에 임시 생성됐던 `view_frames` 원본 출력. 정규 증빙은 `07_*` 파일을 기준으로 본다.

## 확인된 topic

`06_duri_ros2_topic_list_gazebo_spawn_check.txt` 기준으로 다음 핵심 topic이 확인됐다.

```text
/cmd_vel
/odom
/joint_states
/tf
/tf_static
/imu/data
/camera/camera/color/image_raw
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/depth/color/points
```

## 확인된 TF 구조

`07_duri_tf_tree_gazebo_spawn_check.gv` 기준으로 다음 구조가 확인됐다.

```text
odom
-> base_footprint
-> base_link
   -> chassis_link
   -> camera_link
      -> camera_color_optical_frame
      -> camera_depth_optical_frame
   -> gps_link
   -> imu_link
   -> track_left_contact_link
   -> track_right_contact_link
```

## 실행 기준

자세한 실행 절차는 [Duri_Gazebo_Run_Guide.md](../../../../jetson/docs/modeling/Duri_Gazebo_Run_Guide.md)를 기준으로 한다.

