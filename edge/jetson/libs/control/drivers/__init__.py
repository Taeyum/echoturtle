"""Driver exports with lazy imports to avoid hardware initialization on package import."""

__all__ = [
    "DEFAULT_PWM_FREQUENCY",
    "MDD10AConfig",
    "MDD10AController",
    "MotorChannelConfig",
    "PCA9685Config",
    "PCA9685Driver",
]


def __getattr__(name):
    if name in {"DEFAULT_PWM_FREQUENCY", "MDD10AConfig", "MDD10AController", "MotorChannelConfig"}:
        from .mdd10a import DEFAULT_PWM_FREQUENCY, MDD10AConfig, MDD10AController, MotorChannelConfig

        return {
            "DEFAULT_PWM_FREQUENCY": DEFAULT_PWM_FREQUENCY,
            "MDD10AConfig": MDD10AConfig,
            "MDD10AController": MDD10AController,
            "MotorChannelConfig": MotorChannelConfig,
        }[name]

    if name in {"PCA9685Config", "PCA9685Driver"}:
        from .pca9685 import PCA9685Config, PCA9685Driver

        return {
            "PCA9685Config": PCA9685Config,
            "PCA9685Driver": PCA9685Driver,
        }[name]

    raise AttributeError(f"module {__name__!r} has no attribute {name!r}")
