"""Driver exports without importing hardware backends at package import time."""

from importlib import import_module


__all__ = [
    "DEFAULT_PWM_FREQUENCY",
    "MDD10AConfig",
    "MDD10AController",
    "MDD10ATegraConfig",
    "MDD10ATegraController",
    "MotorChannelConfig",
    "PCA9685Config",
    "PCA9685Driver",
    "TegraMotorChannelConfig",
]

_EXPORTS = {
    "DEFAULT_PWM_FREQUENCY": (".mdd10a", "DEFAULT_PWM_FREQUENCY"),
    "MDD10AConfig": (".mdd10a", "MDD10AConfig"),
    "MDD10AController": (".mdd10a", "MDD10AController"),
    "MDD10ATegraConfig": (".mdd10a_tegra", "MDD10ATegraConfig"),
    "MDD10ATegraController": (".mdd10a_tegra", "MDD10ATegraController"),
    "MotorChannelConfig": (".mdd10a", "MotorChannelConfig"),
    "PCA9685Config": (".pca9685", "PCA9685Config"),
    "PCA9685Driver": (".pca9685", "PCA9685Driver"),
    "TegraMotorChannelConfig": (".mdd10a_tegra", "TegraMotorChannelConfig"),
}


def __getattr__(name):
    if name not in _EXPORTS:
        raise AttributeError(f"module {__name__!r} has no attribute {name!r}")

    module_name, attr_name = _EXPORTS[name]
    module = import_module(module_name, __name__)
    return getattr(module, attr_name)
