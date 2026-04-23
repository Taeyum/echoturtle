import os
import sys
import time

# Allow direct script execution from anywhere, including `sudo .../python path/to/script.py`.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.control import RelayConfig, RelayDriver


def main():
    config = RelayConfig(
        pin=HARDWARE_PINS.relay.in_pin,
        active_low=HARDWARE_PINS.relay.active_low,
    )

    with RelayDriver(config=config) as relay:
        try:
            for _ in range(3):
                relay.on()
                print("Relay ON")
                time.sleep(3)

                relay.off()
                print("Relay OFF")
                time.sleep(3)
        except KeyboardInterrupt:
            print("stopped by user")


if __name__ == "__main__":
    main()
