# 로봇 모델 export

## 목적

이 디렉터리는 URDF, RViz2, Gazebo 확인에 사용한 로봇 모델 export 파일과
시각 증빙을 보관한다.

## 구성

- `Mari.step`: Mari source CAD export.
- `mari_visual_mesh.stl`: Mari full housing visual mesh.
- `mari_visual_mesh_without_housing.stl`: `trashbot_description`에서 기본 사용하는 Mari housing 제거 visual mesh.
- `duri_visual_mesh.stl`: `trashbot_description`에서 사용하는 Duri full housing visual mesh.
- `duri_visual_mesh_without_housing.stl`: `trashbot_description`에서 기본 사용하는 Duri housing 제거 visual mesh.
- `mari_view/`: Mari Onshape/RViz2 view capture와 TF 증빙.
- `mari_gazebo/`: Mari Gazebo Classic spawn과 센서 topic 증빙.
- `duri_view/`: Duri CAD/RViz2 view capture와 TF 증빙.
- `duri_gazebo/`: Duri Gazebo Classic spawn, topic, TF 증빙.
- `mari_duri_gazebo/`: Mari/Duri 동시 Gazebo spawn, topic 분리, TF 분리 증빙.
- `onshape_urdf_exports/`: Onshape URDF export archive.

## 현재 요약

- Mari/Duri full housing과 without housing visual mesh는 하드웨어/모델 추적용 자산으로 이곳에 둔다.
- ROS2 Gazebo/RViz 기본 visual은 Mari/Duri 모두 without housing STL을 사용한다.
- 런타임 ROS 패키지 파일은 `edge/jetson/ros2_ws/src/trashbot_description`에 둔다.
- RViz2 증빙 기준으로 현재 TF/modeling 확인에는 Mari/Duri mesh와 센서 frame 정렬이 충분하다.
- Gazebo Classic 증빙은 visual/sensor-topic 확인 기록으로 보관한다.
- Mari/Duri 동시 Gazebo 증빙은 topic namespace와 TF frame prefix 충돌 여부 확인 기록으로 보관한다.
- 일반 설정과 운영 절차는 `edge/jetson/docs/README.md`에서 시작한다. 이 폴더는 물리 모델 export나 시각 증빙을 확인할 때만 본다.

## 메모

- CAD source/export artifact와 ROS2 패키지 파일은 분리한다.
- 런타임 mesh는 `edge/jetson/ros2_ws/src/trashbot_description/meshes/`를 사용한다.
- 이 디렉터리는 문서 증빙과 CAD 추적성을 위해 사용한다.
