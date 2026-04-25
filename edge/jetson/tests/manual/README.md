# manual tests

사람이 하드웨어 앞에서 직접 상태를 보며 검증하는 수동 시험 스크립트를 두는 디렉터리다.

## Responsibility

- 릴레이, 모터, 서보, 센서가 실제 배선 상태에서 동작하는지 확인한다
- 센서 입력 확인용 콘솔과 액추에이터 동작 시퀀스를 이 아래에 둔다
- 테스트 절차와 예상 관찰 결과를 각 하위 디렉터리 `README.md`에 기록한다
- GPIO 모드, 핀 매핑, 드라이버 내부 로직은 여기서 중복 구현하지 않는다

## Rules

- 수동 테스트는 `jetson.libs.control` 또는 그 하위 드라이버를 호출만 한다
- 하드웨어 배선의 단일 원본은 `jetson/configs/hardware/pins.py`다
- 운영용 장기 실행 앱은 `jetson/apps/`에 둔다

## Structure

- `gps/gps_console.py`: GPS 수신 상태 확인
- `imu/imu_console.py`: IMU 입력 확인
- `speaker/speaker_test.py`: Bluetooth 스피커 연결 및 재생 상태 확인
- `encoder/encoder_console.py`: 손으로 돌려 모터 엔코더 raw count 확인
- `encoder/encoder_calibration.py`: 모터로 천천히 돌려 counts-per-revolution 수동 측정
- `relay/relay_test.py`: 릴레이 ON/OFF 시퀀스 확인
- `motor/motor_test.py`: DC 모터 방향/속도 시퀀스 확인
- `servo/servo_test.py`: PCA9685 채널 0~7 서보를 home 기준 50% travel로 순차 확인
