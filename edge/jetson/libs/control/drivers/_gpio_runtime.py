"""Shared Jetson.GPIO runtime helpers for hardware drivers."""

from __future__ import annotations

from collections.abc import Iterable

import Jetson.GPIO as GPIO


def ensure_board_mode(consumer_name: str) -> None:
    """Ensure every GPIO-backed driver uses the same BOARD numbering mode."""
    GPIO.setwarnings(False)
    current_mode = GPIO.getmode()
    if current_mode is None:
        GPIO.setmode(GPIO.BOARD)
        return
    if current_mode != GPIO.BOARD:
        # Some I2C helpers imported by the servo stack set a Jetson.GPIO mode
        # before GPIO-backed drivers touch any pins. Reset that stale mode so
        # motor/encoder/relay code can consistently use BOARD pin numbers.
        GPIO.cleanup()
        GPIO.setmode(GPIO.BOARD)


def setup_output(pin: int, initial: int) -> None:
    """Configure an output pin and recover from stale GPIO state if needed."""
    try:
        GPIO.setup(pin, GPIO.OUT, initial=initial)
    except Exception:
        cleanup_pins([pin])
        GPIO.setup(pin, GPIO.OUT, initial=initial)


def setup_input(pin: int) -> None:
    """Configure an input pin and recover from stale GPIO state if needed."""
    try:
        GPIO.setup(pin, GPIO.IN)
    except Exception:
        cleanup_pins([pin])
        GPIO.setup(pin, GPIO.IN)


def cleanup_pins(pins: Iterable[int]) -> None:
    """Release one or more GPIO pins without surfacing Jetson.GPIO cleanup noise."""
    try:
        GPIO.cleanup(list(pins))
    except Exception:
        pass


def remove_event_detect(pin: int) -> None:
    """Remove edge detection from a pin if it is currently registered."""
    try:
        GPIO.remove_event_detect(pin)
    except Exception:
        pass
