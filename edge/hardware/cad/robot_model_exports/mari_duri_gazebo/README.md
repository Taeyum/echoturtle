# Mari/Duri Gazebo 동시 실행 증빙

## 결론

- 이 폴더는 Mari와 Duri를 Gazebo Classic에서 동시에 spawn한 증빙 자료를 보관한다.
- `2026-05-11` 기준 `gazebo_mari_duri_realsense_light.launch.py` headless 실행에서 두 로봇 spawn이 모두 성공했다.
- Mari topic은 기본 namespace를 사용하고, Duri topic은 `/duri` prefix로 분리된다.
- Mari TF는 `odom -> base_footprint`, Duri TF는 `duri/odom -> duri/base_footprint`로 분리된다.
- `/cmd_vel` 명령은 Mari odom만 변경했고, `/duri/cmd_vel` 명령은 Duri odom만 변경했다.
- GUI 캡처로 Mari와 Duri가 같은 Gazebo world에 동시에 표시되는 것도 기록했다.
- full-housing STL override 실행에서도 Mari/Duri 동시 spawn, topic 분리, odom 샘플 수집이 정상 확인됐다.

## 파일명 규칙

- `01_mari_duri_topic_list_multi_gazebo.txt`
  - 동시 spawn 상태의 `ros2 topic list -t` 결과.
- `02_mari_duri_node_list_multi_gazebo.txt`
  - 동시 spawn 상태의 `ros2 node list` 결과.
- `03_mari_odom_multi_gazebo.txt`
  - 동시 spawn 직후 Mari `/odom` 샘플.
- `04_duri_odom_multi_gazebo.txt`
  - 동시 spawn 직후 Duri `/duri/odom` 샘플.
- `05_mari_duri_tf_tree_multi_gazebo.pdf`
  - 동시 spawn 상태의 `tf2_tools view_frames` 결과.
- `05_mari_duri_tf_tree_multi_gazebo.gv`
  - 위 TF tree의 Graphviz 원본.
- `06_mari_cmd_vel_only_odom_separation.txt`
  - `/cmd_vel` 명령이 Mari `/odom`에만 반영되는지 확인한 기록.
- `07_duri_cmd_vel_only_odom_separation.txt`
  - `/duri/cmd_vel` 명령이 Duri `/duri/odom`에만 반영되는지 확인한 기록.
- `08_mari_duri_gazebo_gui_spawn_check.png`
  - Mari와 Duri가 같은 Gazebo world에 동시에 spawn된 GUI 캡처.
- `09_mari_duri_full_housing_topic_list_multi_gazebo.txt`
  - full-housing STL override 실행 상태의 `ros2 topic list -t` 결과.
- `10_mari_duri_full_housing_robot_description_meshes.txt`
  - full-housing 실행에 사용한 Mari/Duri mesh URI 확인 결과.
- `11_mari_duri_full_housing_odom_samples.txt`
  - full-housing 동시 spawn 상태의 Mari `/odom`, Duri `/duri/odom` 샘플.

## 확인된 topic 분리

핵심 topic은 아래처럼 분리된다.

```text
Mari:
/cmd_vel
/odom
/imu/data
/camera/camera/color/image_raw
/camera/camera/aligned_depth_to_color/image_raw

Duri:
/duri/cmd_vel
/duri/odom
/duri/imu/data
/duri/camera/camera/color/image_raw
/duri/camera/camera/aligned_depth_to_color/image_raw
```

## 확인된 TF 분리

`05_mari_duri_tf_tree_multi_gazebo.gv` 기준:

```text
Mari:
odom
-> base_footprint
-> base_link

Duri:
duri/odom
-> duri/base_footprint
-> duri/base_link
```

## 확인된 cmd_vel 분리

`06_mari_cmd_vel_only_odom_separation.txt` 기준:

```text
/cmd_vel forward 후:
Mari /odom position.x: -0.000040 -> 0.252331
Duri /duri/odom position.x: 약 0.0 유지
```

`07_duri_cmd_vel_only_odom_separation.txt` 기준:

```text
/duri/cmd_vel forward 후:
Mari /odom position.x: 0.252329 -> 0.252324
Duri /duri/odom position.x: 약 0.0 -> 0.141376
```

## 확인된 full-housing STL override

`10_mari_duri_full_housing_robot_description_meshes.txt` 기준:

```text
Mari:
package://trashbot_description/meshes/mari_visual_mesh.stl

Duri:
package://trashbot_description/meshes/duri_visual_mesh.stl
```

## 실행 기준

자세한 실행 절차는 [Mari_Duri_Multi_Gazebo_Run_Guide.md](../../../../jetson/docs/modeling/Mari_Duri_Multi_Gazebo_Run_Guide.md)를 기준으로 한다.
