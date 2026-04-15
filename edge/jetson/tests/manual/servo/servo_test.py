import time
from board import SCL, SDA
import busio
from adafruit_pca9685 import PCA9685

i2c = busio.I2C(SCL, SDA)
pca = PCA9685(i2c)
pca.frequency = 50

SERVO_MIN = 2600
SERVO_MAX = 7200

while True:
    print("SERVO_MIN")
    pca.channels[0].duty_cycle = SERVO_MIN
    time.sleep(2)

    print("SERVO_MAX")
    pca.channels[0].duty_cycle = SERVO_MAX
    time.sleep(2)