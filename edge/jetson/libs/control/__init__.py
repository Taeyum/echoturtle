"""Public control API with lazy imports to avoid GPIO side effects at import time."""

__all__ = [
    "DEFAULT_PWM_FREQUENCY",
    "DifferentialDriveController",
    "MDD10AConfig",
    "MDD10AController",
    "MotorChannelConfig",
    "PCA9685Config",
    "PCA9685Driver",
    "ServoChannelConfig",
    "ServoDriveConfig",
    "ServoDriveController",
]


def __getattr__(name):
    if name == "DifferentialDriveController":
        from .drive.differential_drive import DifferentialDriveController

        return DifferentialDriveController

    if name in {"ServoChannelConfig", "ServoDriveConfig", "ServoDriveController"}:
        from .drive.servo_drive import ServoChannelConfig, ServoDriveConfig, ServoDriveController

        return {
            "ServoChannelConfig": ServoChannelConfig,
            "ServoDriveConfig": ServoDriveConfig,
            "ServoDriveController": ServoDriveController,
        }[name]

    if name in {"DEFAULT_PWM_FREQUENCY", "MDD10AConfig", "MDD10AController", "MotorChannelConfig"}:
        from .drivers.mdd10a import DEFAULT_PWM_FREQUENCY, MDD10AConfig, MDD10AController, MotorChannelConfig

        return {
            "DEFAULT_PWM_FREQUENCY": DEFAULT_PWM_FREQUENCY,
            "MDD10AConfig": MDD10AConfig,
            "MDD10AController": MDD10AController,
            "MotorChannelConfig": MotorChannelConfig,
        }[name]

    if name in {"PCA9685Config", "PCA9685Driver"}:
        from .drivers.pca9685 import PCA9685Config, PCA9685Driver

        return {
            "PCA9685Config": PCA9685Config,
            "PCA9685Driver": PCA9685Driver,
        }[name]

    raise AttributeError(f"module {__name__!r} has no attribute {name!r}")
