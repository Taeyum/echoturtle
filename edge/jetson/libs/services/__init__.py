"""Robot service layer exports with lazy loading to avoid hardware side effects."""

from importlib import import_module
from typing import Any


_EXPORTS = {
    "RobotRuntime": "jetson.libs.services.robot_runtime",
    "RuntimeServerConfig": "jetson.libs.services.robot_runtime",
}


def __getattr__(name: str) -> Any:
    if name not in _EXPORTS:
        raise AttributeError(f"module {__name__!r} has no attribute {name!r}")
    module = import_module(_EXPORTS[name])
    value = getattr(module, name)
    globals()[name] = value
    return value


__all__ = sorted(_EXPORTS.keys())
