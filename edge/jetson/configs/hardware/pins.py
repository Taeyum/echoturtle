from dataclasses import dataclass, field


# Default hardware wiring for the current shared Jetson setup.
# Some pin assignments or polarity values may become robot-specific later; keep
# per-robot overrides under `jetson/configs/robots/<robot>/` when that happens.


@dataclass(frozen=True)
class JetsonIOPinConfig:
    pin_13: str = "gpio"
    pin_16: str = "gpio"
    pin_18: str = "gpio"
    pin_19: str = "gpio"
    pin_21: str = "gpio"
    pin_22: str = "gpio"
    pin_23: str = "gpio"
    pin_24: str = "gpio"
    pin_26: str = "gpio"
    pin_29: str = "GPIO"
    pin_31: str = "GPIO"
    pin_32: str = "pwm7"
    pin_33: str = "pwm5"
    pin_37: str = "gpio"


@dataclass(frozen=True)
class PCA9685WiringConfig:
    vcc_pin: int = 1
    sda_pin: int = 3
    scl_pin: int = 5
    gnd_pin: int = 6
    servo_power: str = "external_5v"
    servo_power_ground: str = "common_ground"


@dataclass(frozen=True)
class MDD10AWiringConfig:
    left_dir_pin: int = 31
    left_pwm_pin: int = 32
    left_forward_high: bool = False
    right_dir_pin: int = 29
    right_pwm_pin: int = 33
    right_forward_high: bool = False
    gnd_pin: int = 34


@dataclass(frozen=True)
class EncoderWiringConfig:
    left_a_pin: int = 16
    left_b_pin: int = 18
    left_invert_direction: bool = False
    right_a_pin: int = 19
    right_b_pin: int = 21
    right_invert_direction: bool = True


@dataclass(frozen=True)
class IMUWiringConfig:
    model: str = "BNO085"
    interface: str = "i2c"
    linux_bus: int = 1
    i2c_address: int = 0x4B
    power_pin: int = 17
    sda_pin: int = 27
    scl_pin: int = 28
    gnd_pin: int = 30
    bus: str = "i2c2"
    logic_level: str = "3.3v"


@dataclass(frozen=True)
class GPSWiringConfig:
    interface: str = "uart"
    model: str = "gy_neo6mv2"
    uart_port: str = "/dev/ttyTHS1"
    baud: int = 9600
    tx_pin: int = 8
    rx_pin: int = 10
    power_pin: int = 4
    gnd_pin: int = 6
    logic_level: str = "3.3v"


@dataclass(frozen=True)
class RelayWiringConfig:
    in_pin: int = 7
    vcc_pin: int = 2
    gnd_pin: int = 6
    active_low: bool = True


@dataclass(frozen=True)
class ServoSlotConfig:
    name: str
    channel: int
    min_duty_cycle: int = 2600
    max_duty_cycle: int = 7200
    min_angle: float = 0.0
    max_angle: float = 180.0
    home_angle: float = 90.0


@dataclass(frozen=True)
class ServoWiringConfig:
    head_x: ServoSlotConfig = field(
        default_factory=lambda: ServoSlotConfig(
            name="head_x",
            channel=0,
            min_angle=45.0,
            max_angle=135.0,
            home_angle=90.0,
        )
    )
    head_y: ServoSlotConfig = field(
        default_factory=lambda: ServoSlotConfig(
            name="head_y",
            channel=1,
            min_angle=45.0,
            max_angle=115.0,
            home_angle=90.0,
        )
    )
    front_left_x: ServoSlotConfig = field(
        default_factory=lambda: ServoSlotConfig(
            name="front_left_x",
            channel=2,
            min_angle=45.0,
            max_angle=135.0,
            home_angle=90.0,
        )
    )
    front_left_y: ServoSlotConfig = field(
        default_factory=lambda: ServoSlotConfig(
            name="front_left_y",
            channel=3,
            min_angle=45.0,
            max_angle=135.0,
            home_angle=90.0,
        )
    )
    front_right_x: ServoSlotConfig = field(
        default_factory=lambda: ServoSlotConfig(
            name="front_right_x",
            channel=4,
            min_angle=45.0,
            max_angle=135.0,
            home_angle=90.0,
        )
    )
    front_right_y: ServoSlotConfig = field(
        default_factory=lambda: ServoSlotConfig(
            name="front_right_y",
            channel=5,
            min_angle=45.0,
            max_angle=135.0,
            home_angle=90.0,
        )
    )
    rear_left_x: ServoSlotConfig = field(
        default_factory=lambda: ServoSlotConfig(
            name="rear_left_x",
            channel=6,
            min_angle=45.0,
            max_angle=135.0,
            home_angle=90.0,
        )
    )
    rear_right_x: ServoSlotConfig = field(
        default_factory=lambda: ServoSlotConfig(
            name="rear_right_x",
            channel=7,
            min_angle=45.0,
            max_angle=135.0,
            home_angle=90.0,
        )
    )


@dataclass(frozen=True)
class HardwarePinConfig:
    jetson_io: JetsonIOPinConfig = field(default_factory=JetsonIOPinConfig)
    pca9685: PCA9685WiringConfig = field(default_factory=PCA9685WiringConfig)
    mdd10a: MDD10AWiringConfig = field(default_factory=MDD10AWiringConfig)
    encoder: EncoderWiringConfig = field(default_factory=EncoderWiringConfig)
    imu: IMUWiringConfig = field(default_factory=IMUWiringConfig)
    gps: GPSWiringConfig = field(default_factory=GPSWiringConfig)
    relay: RelayWiringConfig = field(default_factory=RelayWiringConfig)
    servos: ServoWiringConfig = field(default_factory=ServoWiringConfig)


HARDWARE_PINS = HardwarePinConfig()
