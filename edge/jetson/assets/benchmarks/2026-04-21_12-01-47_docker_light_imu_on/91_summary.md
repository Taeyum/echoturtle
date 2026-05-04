# 2026-04-21_12-01-47 Docker light 벤치마크 요약

## 자동 요약

- 프리셋: `light`
- IMU: mode `on`, topic `/imu/data`, hz `69.225`
- 측정 시간: `20s`
- 프로파일: `424x240x15` / `424x240x15`
- detection rate / queue: `2` / `15`
- image hz: color `14.989`, depth `14.992`
- odom/mapData hz: `9.539` / `1.768`
- odom 품질: 평균 `57.1`, 최소-최대 `0~84`
- odom 지연: 평균 `0.1592s`, 최소-최대 `0.0884~0.4586s`
- RTAB-Map delay: 평균 `0.1680s`
- VDD_IN: 평균 `9128mW`, 최소-최대 `8780~9477mW`
- odom_info: matches `119`, inliers `63`, features `119`, local map `356`

## 참고 파일

- [`README.md`](./README.md): 실행 조건과 산출물 설명
- [`10_tegrastats.txt`](./10_tegrastats.txt): Jetson 자원 사용량 원본
- [`11_camera.log`](./11_camera.log): camera 서비스 로그
- [`12_rtabmap.log`](./12_rtabmap.log): rtabmap 서비스 로그
- [`20_color_hz.txt`](./20_color_hz.txt): color hz 원본
- [`21_aligned_depth_hz.txt`](./21_aligned_depth_hz.txt): depth hz 원본
- [`22_odom_hz.txt`](./22_odom_hz.txt): odom hz 원본
- [`23_mapdata_hz.txt`](./23_mapdata_hz.txt): mapData hz 원본
