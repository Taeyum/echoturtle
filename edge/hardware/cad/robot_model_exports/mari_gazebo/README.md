# Mari Gazebo 증빙

## 결론

- 이 폴더는 Mari 모델을 Gazebo Classic에서 띄운 증빙 자료를 보관한다.
- `2026-04-28` 기준으로 debug box visual과 full STL visual 모두 Gazebo GUI에서 확인했다.
- full STL visual 캡처에서 카메라 박스도 Mari 상단 위치에 맞게 표시되는 것을 확인했다.
- `2026-05-11` 기준 Gazebo/RViz 기본 visual은 housing 제거 STL로 통일한다.
- Mari 기준 속도인 직진 `linear.x=0.12`, 회전 `angular.z=0.5`에 대한 `/odom` 변화도 저장했다.
- 같은 날짜 기준으로 Gazebo 가상 `/odom`, `/imu/data`, RGB image, depth image, camera_info topic 수신도 확인했다.
- 이후 RViz2/Gazebo 장착 높이를 맞추기 위해 `camera_z`는 캡처 시점보다 `10 mm` 낮춘 `0.112174 m`로 조정했다.
- 현재 Jetson arm64 Humble apt 저장소에서는 당시 Gazebo Classic ROS 패키지 세트가 바로 설치되지 않으므로, 이 폴더는 실행 가이드가 아니라 증빙 보관소로 본다.

## 파일명 규칙

- `01_mari_gazebo_debug_box_visual_baseline.png`
  - `use_mesh_visual:=false` 기준 Gazebo debug box visual 기준선 캡처
- `02_mari_gazebo_full_stl_visual_success.png`
  - `use_mesh_visual:=true` 기준 Gazebo full STL visual과 카메라 박스 표시 성공 캡처
- `03_mari_gazebo_without_housing_visual_success.png`
  - `mari_visual_mesh_without_housing.stl` 기준 Gazebo housing 제거 visual 캡처
- `12_mari_odom_after_forward_cmd_vel.txt`
  - `/cmd_vel` 직진 `linear.x=0.12`, `angular.z=0.0` 명령 전후 `/odom` 기록.
- `13_mari_odom_after_rotate_cmd_vel.txt`
  - `/cmd_vel` 회전 `linear.x=0.0`, `angular.z=0.5` 명령 전후 `/odom` 기록.

## 실행 기준

자세한 실행 절차는 [Mari_Gazebo_Run_Guide.md](../../../../jetson/docs/modeling/Mari_Gazebo_Run_Guide.md)를 기준으로 한다.

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

ros2 launch trashbot_description gazebo_mari.launch.py
ros2 launch trashbot_description gazebo_mari.launch.py \
  mesh_file:=package://trashbot_description/meshes/mari_visual_mesh.stl
```

## 센서 topic 확인 기준

```bash
cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

python3 src/trashbot_description/scripts/check_mari_gazebo_sensor_topics.py
```

확인 대상:

```text
/odom
/imu/data
/camera/camera/color/image_raw
/camera/camera/aligned_depth_to_color/image_raw
/camera/camera/color/camera_info
/camera/camera/aligned_depth_to_color/camera_info
```

## 증빙 목록

- [01_mari_gazebo_debug_box_visual_baseline.png](./01_mari_gazebo_debug_box_visual_baseline.png)
- [02_mari_gazebo_full_stl_visual_success.png](./02_mari_gazebo_full_stl_visual_success.png)
- [03_mari_gazebo_without_housing_visual_success.png](./03_mari_gazebo_without_housing_visual_success.png)
- [12_mari_odom_after_forward_cmd_vel.txt](./12_mari_odom_after_forward_cmd_vel.txt)
- [13_mari_odom_after_rotate_cmd_vel.txt](./13_mari_odom_after_rotate_cmd_vel.txt)

## 확인된 cmd_vel 결과

`12_mari_odom_after_forward_cmd_vel.txt` 기준:

```text
position.x: -0.000001 -> 0.407327
twist.linear.x: 0.1200000017
```

`13_mari_odom_after_rotate_cmd_vel.txt` 기준:

```text
orientation.z: -0.000313 -> 0.484666
orientation.w: 0.9999999 -> 0.874699
twist.angular.z: 0.5
```
