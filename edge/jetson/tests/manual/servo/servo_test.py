import time
import sys
import os

# Add parent directory to path for imports
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.control import ServoChannelConfig, ServoDriveConfig, ServoDriveController

SERVO_SLOT = HARDWARE_PINS.servos.neck_pan

config = ServoDriveConfig(
    servos={
        SERVO_SLOT.name: ServoChannelConfig(
            channel=SERVO_SLOT.channel,
            min_duty_cycle=SERVO_SLOT.min_duty_cycle,
            max_duty_cycle=SERVO_SLOT.max_duty_cycle,
            min_angle=SERVO_SLOT.min_angle,
            max_angle=SERVO_SLOT.max_angle,
            home_angle=SERVO_SLOT.home_angle,
        )
    }
)

with ServoDriveController(config=config) as controller:
    while True:
        print("home")
        controller.move_all_home()
        time.sleep(2)

        print("max")
        controller.set_angle(SERVO_SLOT.name, SERVO_SLOT.max_angle)
        time.sleep(2)

        print("min")
        controller.set_angle(SERVO_SLOT.name, SERVO_SLOT.min_angle)
        time.sleep(2)
