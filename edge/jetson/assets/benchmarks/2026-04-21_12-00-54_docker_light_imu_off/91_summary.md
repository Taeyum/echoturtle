# 2026-04-21_12-00-54 Docker light 벤치마크 요약

## 자동 요약

- 프리셋: `light`
- IMU: mode `off`, topic `/imu/disabled`, hz `n/a`
- 측정 시간: `20s`
- 프로파일: `424x240x15` / `424x240x15`
- detection rate / queue: `2` / `15`
- image hz: color `14.976`, depth `14.990`
- odom/mapData hz: `10.410` / `1.828`
- odom 품질: 평균 `56.4`, 최소-최대 `0~86`
- odom 지연: 평균 `0.1459s`, 최소-최대 `0.0889~0.4490s`
- RTAB-Map delay: 평균 `0.1488s`
- VDD_IN: 평균 `9018mW`, 최소-최대 `8805~9437mW`
- odom_info: matches `111`, inliers `51`, features `111`, local map `360`

## 참고 파일

- [`README.md`](./README.md): 실행 조건과 산출물 설명
- [`10_tegrastats.txt`](./10_tegrastats.txt): Jetson 자원 사용량 원본
- [`11_camera.log`](./11_camera.log): camera 서비스 로그
- [`12_rtabmap.log`](./12_rtabmap.log): rtabmap 서비스 로그
- [`20_color_hz.txt`](./20_color_hz.txt): color hz 원본
- [`21_aligned_depth_hz.txt`](./21_aligned_depth_hz.txt): depth hz 원본
- [`22_odom_hz.txt`](./22_odom_hz.txt): odom hz 원본
- [`23_mapdata_hz.txt`](./23_mapdata_hz.txt): mapData hz 원본
