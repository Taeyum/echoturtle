from dataclasses import dataclass


DEPENDENCY_INSTALL_STEPS = [
    "sudo apt update",
    "sudo apt install -y python3-pip python3-dev python3-venv python3-smbus i2c-tools",
    "source .venv/bin/activate",
    "pip install --upgrade pip",
    "pip install adafruit-blinka adafruit-circuitpython-bno08x adafruit-extended-bus pyserial smbus2",
]


@dataclass(frozen=True)
class BNO085Config:
    interface: str = "i2c"
    bus: int = 1
    address: int = 0x4B
    uart_port: str = "/dev/ttyTHS1"
    baud: int = 3000000
    enable_accelerometer: bool = True
    enable_gyroscope: bool = True
    enable_magnetometer: bool = True
    enable_rotation_vector: bool = True


@dataclass(frozen=True)
class BNO085Sample:
    acceleration: tuple[float, float, float] | None = None
    gyro: tuple[float, float, float] | None = None
    magnetic: tuple[float, float, float] | None = None
    quaternion: tuple[float, float, float, float] | None = None


class BNO085Driver:
    def __init__(self, config: BNO085Config | None = None):
        self.config = config or BNO085Config()
        self._sensor = None
        self._uart = None

    def setup(self):
        if self._sensor is not None:
            return

        if self.config.interface == "i2c":
            self._sensor = self._make_bno_i2c(self.config.bus, self.config.address)
        elif self.config.interface == "uart":
            self._sensor = self._make_bno_uart(self.config.uart_port, self.config.baud)
        else:
            raise ValueError(f"Unsupported BNO085 interface: {self.config.interface}")

        self._enable_default_reports()

    def read_sample(self) -> BNO085Sample:
        self.setup()
        return BNO085Sample(
            acceleration=self._sensor.acceleration,
            gyro=self._sensor.gyro,
            magnetic=self._sensor.magnetic,
            quaternion=self._sensor.quaternion,
        )

    def cleanup(self):
        if self._uart is not None:
            try:
                self._uart.close()
            except Exception:
                pass
            self._uart = None
        self._sensor = None

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()

    def _enable_default_reports(self):
        try:
            from adafruit_bno08x import (
                BNO_REPORT_ACCELEROMETER,
                BNO_REPORT_GYROSCOPE,
                BNO_REPORT_MAGNETOMETER,
                BNO_REPORT_ROTATION_VECTOR,
            )
        except ModuleNotFoundError:
            raise

        if self.config.enable_accelerometer:
            self._sensor.enable_feature(BNO_REPORT_ACCELEROMETER)
        if self.config.enable_gyroscope:
            self._sensor.enable_feature(BNO_REPORT_GYROSCOPE)
        if self.config.enable_magnetometer:
            self._sensor.enable_feature(BNO_REPORT_MAGNETOMETER)
        if self.config.enable_rotation_vector:
            self._sensor.enable_feature(BNO_REPORT_ROTATION_VECTOR)

    def _make_bno_i2c(self, bus: int, address: int):
        from adafruit_extended_bus import ExtendedI2C
        from adafruit_bno08x.i2c import BNO08X_I2C

        i2c = ExtendedI2C(bus)
        sensor = BNO08X_I2C(i2c, address=address, debug=False)
        # Defensive: ensure packet-level debug dump is always off.
        if hasattr(sensor, "_debug"):
            sensor._debug = False
        return sensor

    def _make_bno_uart(self, port: str, baud: int):
        import serial
        from adafruit_bno08x.uart import BNO08X_UART

        self._uart = serial.Serial(port, baudrate=baud, timeout=1)
        sensor = BNO08X_UART(self._uart, debug=False)
        # Defensive: ensure packet-level debug dump is always off.
        if hasattr(sensor, "_debug"):
            sensor._debug = False
        return sensor
