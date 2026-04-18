from dataclasses import dataclass, field


@dataclass(frozen=True)
class JetsonIOPinConfig:
    pin_29: str = "GPIO"
    pin_31: str = "GPIO"
    pin_32: str = "pwm7"
    pin_33: str = "pwm5"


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
    right_dir_pin: int = 29
    right_pwm_pin: int = 33
    gnd_pin: int = 34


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
    neck_pan: ServoSlotConfig = field(default_factory=lambda: ServoSlotConfig(name="neck_pan", channel=0))
    neck_tilt: ServoSlotConfig = field(default_factory=lambda: ServoSlotConfig(name="neck_tilt", channel=1))
    front_left_x: ServoSlotConfig = field(default_factory=lambda: ServoSlotConfig(name="front_left_x", channel=2))
    front_left_y: ServoSlotConfig = field(default_factory=lambda: ServoSlotConfig(name="front_left_y", channel=3))
    front_right_x: ServoSlotConfig = field(default_factory=lambda: ServoSlotConfig(name="front_right_x", channel=4))
    front_right_y: ServoSlotConfig = field(default_factory=lambda: ServoSlotConfig(name="front_right_y", channel=5))
    rear_left_y: ServoSlotConfig = field(default_factory=lambda: ServoSlotConfig(name="rear_left_y", channel=6))
    rear_right_y: ServoSlotConfig = field(default_factory=lambda: ServoSlotConfig(name="rear_right_y", channel=7))


@dataclass(frozen=True)
class HardwarePinConfig:
    jetson_io: JetsonIOPinConfig = field(default_factory=JetsonIOPinConfig)
    pca9685: PCA9685WiringConfig = field(default_factory=PCA9685WiringConfig)
    mdd10a: MDD10AWiringConfig = field(default_factory=MDD10AWiringConfig)
    servos: ServoWiringConfig = field(default_factory=ServoWiringConfig)


HARDWARE_PINS = HardwarePinConfig()
