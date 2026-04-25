# control

실제 시스템에서 재사용할 제어 로직을 두는 디렉터리다.

## Structure

- `drivers/_gpio_runtime.py`: Jetson GPIO mode, pin setup, cleanup 정책의 단일 runtime 레이어
- `drivers/mdd10a.py`: `BOARD` 핀 번호 설정을 받아 내부적으로 통일된 GPIO runtime 경로로 제어하는 MDD10A 하드웨어 드라이버
- `drivers/relay.py`: BOARD 핀 번호 기반 단일 릴레이 하드웨어 드라이버
- `drivers/encoder.py`: BOARD 핀 번호 기반 모터 엔코더 하드웨어 드라이버
- `drivers/pca9685.py`: PCA9685 하드웨어 드라이버
- `drivers/gps.py`: `gpsd`에 연결해 GPS 상태를 읽는 경량 드라이버
- `drivers/bluetooth_speaker.py`: `bluetoothctl`로 Bluetooth 스피커 연결 상태를 제어하는 드라이버
- `drive/differential_drive.py`: 좌우 바퀴를 조합해 전후진, 회전 등을 수행하는 상위 구동 로직
- `drive/dc_motor_drive.py`: 좌우 DC 모터 속도를 장치 단위로 제어하는 상위 로직
- `drive/combined_drive.py`: DC 모터와 서보를 함께 제어하는 상위 로직
- `drive/servo_drive.py`: 여러 서보를 이름과 각도 기준으로 제어하는 상위 로직

## GPIO Policy

- Jetson GPIO를 사용하는 모든 드라이버는 `BOARD` mode를 공통으로 사용한다.
- 핀 setup, cleanup, stale state recovery는 `drivers/_gpio_runtime.py`에서만 처리한다.
- 수동 테스트와 앱은 GPIO 세부 정책을 다시 구현하지 않고 드라이버를 호출만 한다.

## Example

```python
from jetson.libs.control import DifferentialDriveController

with DifferentialDriveController() as controller:
    controller.forward(0.3)
    controller.turn_left(0.2)
    controller.stop()
```

```python
from jetson.libs.control import ServoChannelConfig, ServoDriveConfig, ServoDriveController

config = ServoDriveConfig(
    servos={
        "pan": ServoChannelConfig(channel=0, home_angle=90),
        "tilt": ServoChannelConfig(channel=1, home_angle=90),
    }
)

with ServoDriveController(config=config) as controller:
    controller.move_all_home()
    controller.set_angle("pan", 120)
```
