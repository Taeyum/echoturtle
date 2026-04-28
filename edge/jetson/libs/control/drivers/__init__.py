"""Driver exports without importing hardware backends at package import time."""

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
    "GPSConfig",
    "GPSDriver",
    "GPSSample",
    "DualEncoderConfig",
    "DualMotorEncoderDriver",
    "EncoderChannelConfig",
    "DEFAULT_PWM_FREQUENCY",
    "MDD10AConfig",
    "MDD10AController",
    "MotorChannelConfig",
    "PCA9685Config",
    "PCA9685Driver",
    "RelayConfig",
    "RelayDriver",
]

_EXPORTS = {
    "BNO085Config": (".bno085", "BNO085Config"),
    "BNO085Driver": (".bno085", "BNO085Driver"),
    "BNO085Sample": (".bno085", "BNO085Sample"),
    "BluetoothSpeakerConfig": (".bluetooth_speaker", "BluetoothSpeakerConfig"),
    "BluetoothSpeakerDriver": (".bluetooth_speaker", "BluetoothSpeakerDriver"),
    "BluetoothSpeakerError": (".bluetooth_speaker", "BluetoothSpeakerError"),
    "BluetoothSpeakerInterrupted": (".bluetooth_speaker", "BluetoothSpeakerInterrupted"),
    "BluetoothSpeakerStatus": (".bluetooth_speaker", "BluetoothSpeakerStatus"),
    "GPSConfig": (".gps", "GPSConfig"),
    "GPSDriver": (".gps", "GPSDriver"),
    "GPSSample": (".gps", "GPSSample"),
    "DualEncoderConfig": (".encoder", "DualEncoderConfig"),
    "DualMotorEncoderDriver": (".encoder", "DualMotorEncoderDriver"),
    "EncoderChannelConfig": (".encoder", "EncoderChannelConfig"),
    "DEFAULT_PWM_FREQUENCY": (".mdd10a", "DEFAULT_PWM_FREQUENCY"),
    "MDD10AConfig": (".mdd10a", "MDD10AConfig"),
    "MDD10AController": (".mdd10a", "MDD10AController"),
    "MotorChannelConfig": (".mdd10a", "MotorChannelConfig"),
    "PCA9685Config": (".pca9685", "PCA9685Config"),
    "PCA9685Driver": (".pca9685", "PCA9685Driver"),
    "RelayConfig": (".relay", "RelayConfig"),
    "RelayDriver": (".relay", "RelayDriver"),
}


def __getattr__(name):
    if name not in _EXPORTS:
        raise AttributeError(f"module {__name__!r} has no attribute {name!r}")

    module_name, attr_name = _EXPORTS[name]
    module = import_module(module_name, __name__)
    return getattr(module, attr_name)
