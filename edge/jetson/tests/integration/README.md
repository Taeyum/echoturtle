# integration tests

여러 하드웨어 드라이버나 제어 계층을 함께 실행해 상호작용을 확인하는 테스트 디렉터리다.

- `combined_drive/`: DC 모터와 PCA9685 서보를 같은 프로세스에서 동시에 제어할 수 있는지 확인
- `motor_encoder/`: DC 모터를 실제로 구동하면서 좌/우 엔코더 count, cps, state를 함께 관측
- `sensor_monitor/`: 엔코더, IMU, GPS 상태를 한 콘솔 화면에서 동시에 관측

사람이 직접 보고 판단하거나 `Ctrl-C`로 측정을 끝내는 절차는 `jetson/tests/manual/`에 둔다.
