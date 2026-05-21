"""Public control API without importing hardware backends at module import time."""

from importlib import import_module


__all__ = [
    "BNO085Config",
    "BNO085Driver",
    "BNO085Sample",
    "BluetoothSpeakerConfig",
    "BluetoothSpeakerDriver",
    "BluetoothSpeakerError",
    "BluetoothSpeakerInterrupted",
    "BluetoothSpeakerStatus",
    "CombinedDriveConfig",
    "CombinedDriveController",
    "DEFAULT_PWM_FREQUENCY",
    "DCMotorDriveController",
    "DifferentialDriveController",
    "DualEncoderConfig",
    "DualMotorEncoderDriver",
    "EncoderChannelConfig",
    "GPSConfig",
    "GPSDriver",
    "GPSSample",
    "MDD10AConfig",
    "MDD10AController",
    "MotorChannelConfig",
    "PCA9685Config",
    "PCA9685Driver",
    "RelayConfig",
    "RelayDriver",
    "ServoChannelConfig",
    "ServoDriveConfig",
    "ServoDriveController",
]

_EXPORTS = {
    "BNO085Config": (".drivers.bno085", "BNO085Config"),
    "BNO085Driver": (".drivers.bno085", "BNO085Driver"),
    "BNO085Sample": (".drivers.bno085", "BNO085Sample"),
    "BluetoothSpeakerConfig": (".drivers.bluetooth_speaker", "BluetoothSpeakerConfig"),
    "BluetoothSpeakerDriver": (".drivers.bluetooth_speaker", "BluetoothSpeakerDriver"),
    "BluetoothSpeakerError": (".drivers.bluetooth_speaker", "BluetoothSpeakerError"),
    "BluetoothSpeakerInterrupted": (".drivers.bluetooth_speaker", "BluetoothSpeakerInterrupted"),
    "BluetoothSpeakerStatus": (".drivers.bluetooth_speaker", "BluetoothSpeakerStatus"),
    "CombinedDriveConfig": (".drive.combined_drive", "CombinedDriveConfig"),
    "CombinedDriveController": (".drive.combined_drive", "CombinedDriveController"),
    "DEFAULT_PWM_FREQUENCY": (".drivers.mdd10a", "DEFAULT_PWM_FREQUENCY"),
    "DCMotorDriveController": (".drive.dc_motor_drive", "DCMotorDriveController"),
    "DifferentialDriveController": (".drive.differential_drive", "DifferentialDriveController"),
    "DualEncoderConfig": (".drivers.encoder", "DualEncoderConfig"),
    "DualMotorEncoderDriver": (".drivers.encoder", "DualMotorEncoderDriver"),
    "EncoderChannelConfig": (".drivers.encoder", "EncoderChannelConfig"),
    "GPSConfig": (".drivers.gps", "GPSConfig"),
    "GPSDriver": (".drivers.gps", "GPSDriver"),
    "GPSSample": (".drivers.gps", "GPSSample"),
    "MDD10AConfig": (".drivers.mdd10a", "MDD10AConfig"),
    "MDD10AController": (".drivers.mdd10a", "MDD10AController"),
    "MotorChannelConfig": (".drivers.mdd10a", "MotorChannelConfig"),
    "PCA9685Config": (".drivers.pca9685", "PCA9685Config"),
    "PCA9685Driver": (".drivers.pca9685", "PCA9685Driver"),
    "RelayConfig": (".drivers.relay", "RelayConfig"),
    "RelayDriver": (".drivers.relay", "RelayDriver"),
    "ServoChannelConfig": (".drive.servo_drive", "ServoChannelConfig"),
    "ServoDriveConfig": (".drive.servo_drive", "ServoDriveConfig"),
    "ServoDriveController": (".drive.servo_drive", "ServoDriveController"),
}


def __getattr__(name):
    if name not in _EXPORTS:
        raise AttributeError(f"module {__name__!r} has no attribute {name!r}")

    module_name, attr_name = _EXPORTS[name]
    module = import_module(module_name, __name__)
    return getattr(module, attr_name)
