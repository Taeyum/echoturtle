"""Public control API without importing hardware backends at module import time."""

from importlib import import_module


__all__ = [
    "CombinedDriveConfig",
    "CombinedDriveController",
    "DEFAULT_PWM_FREQUENCY",
    "DCMotorDriveController",
    "DifferentialDriveController",
    "MDD10AConfig",
    "MDD10AController",
    "MDD10ATegraConfig",
    "MDD10ATegraController",
    "MotorChannelConfig",
    "PCA9685Config",
    "PCA9685Driver",
    "ServoChannelConfig",
    "ServoDriveConfig",
    "ServoDriveController",
    "TegraMotorChannelConfig",
]

_EXPORTS = {
    "CombinedDriveConfig": (".drive.combined_drive", "CombinedDriveConfig"),
    "CombinedDriveController": (".drive.combined_drive", "CombinedDriveController"),
    "DEFAULT_PWM_FREQUENCY": (".drivers.mdd10a", "DEFAULT_PWM_FREQUENCY"),
    "DCMotorDriveController": (".drive.dc_motor_drive", "DCMotorDriveController"),
    "DifferentialDriveController": (".drive.differential_drive", "DifferentialDriveController"),
    "MDD10AConfig": (".drivers.mdd10a", "MDD10AConfig"),
    "MDD10AController": (".drivers.mdd10a", "MDD10AController"),
    "MDD10ATegraConfig": (".drivers.mdd10a_tegra", "MDD10ATegraConfig"),
    "MDD10ATegraController": (".drivers.mdd10a_tegra", "MDD10ATegraController"),
    "MotorChannelConfig": (".drivers.mdd10a", "MotorChannelConfig"),
    "PCA9685Config": (".drivers.pca9685", "PCA9685Config"),
    "PCA9685Driver": (".drivers.pca9685", "PCA9685Driver"),
    "ServoChannelConfig": (".drive.servo_drive", "ServoChannelConfig"),
    "ServoDriveConfig": (".drive.servo_drive", "ServoDriveConfig"),
    "ServoDriveController": (".drive.servo_drive", "ServoDriveController"),
    "TegraMotorChannelConfig": (".drivers.mdd10a_tegra", "TegraMotorChannelConfig"),
}


def __getattr__(name):
    if name not in _EXPORTS:
        raise AttributeError(f"module {__name__!r} has no attribute {name!r}")

    module_name, attr_name = _EXPORTS[name]
    module = import_module(module_name, __name__)
    return getattr(module, attr_name)
