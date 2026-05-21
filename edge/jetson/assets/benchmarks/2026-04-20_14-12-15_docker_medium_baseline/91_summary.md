# 2026-04-20_14-12-15 Docker medium 벤치마크 요약

## 자동 요약

- 프리셋: `medium`
- IMU: mode `n/a`, topic `n/a`, hz `n/a`
- 측정 시간: `20s`
- 프로파일: `640x360x15` / `640x360x15`
- detection rate / queue: `2` / `20`
- image hz: color `14.300`, depth `14.983`
- odom/mapData hz: `5.310` / `1.522`
- odom 품질: 평균 `325.2`, 최소-최대 `0~494`
- odom 지연: 평균 `0.2020s`, 최소-최대 `0.1007~0.5248s`
- RTAB-Map delay: 평균 `0.2749s`
- VDD_IN: 평균 `7103mW`, 최소-최대 `6705~8661mW`
- odom_info: matches `448`, inliers `335`, features `801`, local map `892`

## 참고 파일

- [`README.md`](./README.md): 실행 조건과 산출물 설명
- [`10_tegrastats.txt`](./10_tegrastats.txt): Jetson 자원 사용량 원본
- [`11_camera.log`](./11_camera.log): camera 서비스 로그
- [`12_rtabmap.log`](./12_rtabmap.log): rtabmap 서비스 로그
- [`20_color_hz.txt`](./20_color_hz.txt): color hz 원본
- [`21_aligned_depth_hz.txt`](./21_aligned_depth_hz.txt): depth hz 원본
- [`22_odom_hz.txt`](./22_odom_hz.txt): odom hz 원본
- [`23_mapdata_hz.txt`](./23_mapdata_hz.txt): mapData hz 원본
