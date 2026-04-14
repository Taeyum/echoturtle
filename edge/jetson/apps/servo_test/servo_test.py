import Jetson.GPIO as GPIO
import time

PIN = 32   # 물리 핀 번호

GPIO.setmode(GPIO.BOARD)
GPIO.setup(PIN, GPIO.OUT)

pwm = GPIO.PWM(PIN, 50)  # 50Hz (서보 표준)
pwm.start(7.5)           # 가운데 위치

try:
    while True:

        print("left")
        pwm.ChangeDutyCycle(5)
        time.sleep(1)

        print("right")
        pwm.ChangeDutyCycle(10)
        time.sleep(1)

finally:
    pwm.stop()
    GPIO.cleanup()