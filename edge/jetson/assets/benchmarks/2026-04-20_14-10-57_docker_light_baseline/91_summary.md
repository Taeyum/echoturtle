# 2026-04-20_14-10-57 Docker light 벤치마크 요약

## 자동 요약

- 프리셋: `light`
- IMU: mode `n/a`, topic `n/a`, hz `n/a`
- 측정 시간: `20s`
- 프로파일: `424x240x15` / `424x240x15`
- detection rate / queue: `2` / `15`
- image hz: color `14.989`, depth `14.989`
- odom/mapData hz: `14.991` / `1.874`
- odom 품질: 평균 `198.7`, 최소-최대 `0~254`
- odom 지연: 평균 `0.1270s`, 최소-최대 `0.0852~0.1855s`
- RTAB-Map delay: 평균 `0.1581s`
- VDD_IN: 평균 `6777mW`, 최소-최대 `6586~8385mW`
- odom_info: matches `245`, inliers `214`, features `398`, local map `394`

## 참고 파일

- [`README.md`](./README.md): 실행 조건과 산출물 설명
- [`10_tegrastats.txt`](./10_tegrastats.txt): Jetson 자원 사용량 원본
- [`11_camera.log`](./11_camera.log): camera 서비스 로그
- [`12_rtabmap.log`](./12_rtabmap.log): rtabmap 서비스 로그
- [`20_color_hz.txt`](./20_color_hz.txt): color hz 원본
- [`21_aligned_depth_hz.txt`](./21_aligned_depth_hz.txt): depth hz 원본
- [`22_odom_hz.txt`](./22_odom_hz.txt): odom hz 원본
- [`23_mapdata_hz.txt`](./23_mapdata_hz.txt): mapData hz 원본
