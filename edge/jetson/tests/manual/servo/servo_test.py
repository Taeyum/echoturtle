import time
import sys
import os

# Add parent directory to path for imports
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

from jetson.libs.control import ServoChannelConfig, ServoDriveConfig, ServoDriveController

config = ServoDriveConfig(
    servos={
        "servo0": ServoChannelConfig(
            channel=0,
            min_duty_cycle=2600,
            max_duty_cycle=7200,
            min_angle=0,
            max_angle=180,
            home_angle=90,
        )
    }
)

with ServoDriveController(config=config) as controller:
    while True:
        print("home")
        controller.move_all_home()
        time.sleep(2)

        print("max")
        controller.set_angle("servo0", 180)
        time.sleep(2)

        print("min")
        controller.set_angle("servo0", 0)
        time.sleep(2)
