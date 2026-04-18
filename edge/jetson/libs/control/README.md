# control

실제 시스템에서 재사용할 제어 로직을 두는 디렉터리다.

## Structure

- `drivers/mdd10a.py`: Jetson GPIO 기반 MDD10A 하드웨어 드라이버
- `drivers/mdd10a_tegra.py`: `TEGRA_SOC` 핀 이름 기반 MDD10A 하드웨어 드라이버
- `drivers/pca9685.py`: PCA9685 하드웨어 드라이버
- `drive/differential_drive.py`: 좌우 바퀴를 조합해 전후진, 회전 등을 수행하는 상위 구동 로직
- `drive/servo_drive.py`: 여러 서보를 이름과 각도 기준으로 제어하는 상위 로직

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
