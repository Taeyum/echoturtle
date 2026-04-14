#!/usr/bin/env python3

"""Minimal PCA9685 test for servo channel 0 only."""

from __future__ import annotations

import argparse
import math
import time

try:
    from smbus2 import SMBus
except ImportError as exc:
    SMBus = None
    IMPORT_ERROR = exc
else:
    IMPORT_ERROR = None

MODE1 = 0x00
PRESCALE = 0xFE
LED0_ON_L = 0x06

MODE1_RESTART = 0x80
MODE1_SLEEP = 0x10
MODE1_AI = 0x20

DEFAULT_BUS = 7
DEFAULT_ADDRESS = 0x40
DEFAULT_FREQUENCY = 50
DEFAULT_CHANNEL = 0
DEFAULT_HOLD_SECONDS = 1.5


class MinimalPCA9685:
    def __init__(self, bus_number: int, address: int, frequency_hz: int) -> None:
        if SMBus is None:
            raise ImportError(
                "Missing smbus2 dependency. Install smbus2 first. "
                f"Original error: {IMPORT_ERROR}"
            )

        self.address = address
        self.frequency_hz = frequency_hz
        self.bus = SMBus(bus_number)
        self._initialize()

    def _initialize(self) -> None:
        old_mode = self.read_byte(MODE1)
        sleep_mode = (old_mode & 0x7F) | MODE1_SLEEP
        prescale = self._calculate_prescale(self.frequency_hz)

        self.write_byte(MODE1, sleep_mode)
        self.write_byte(PRESCALE, prescale)
        self.write_byte(MODE1, MODE1_AI)
        time.sleep(0.005)
        self.write_byte(MODE1, MODE1_AI | MODE1_RESTART)

    def _calculate_prescale(self, frequency_hz: int) -> int:
        prescale_value = 25_000_000.0 / (4096 * frequency_hz) - 1
        return max(3, min(255, int(math.floor(prescale_value + 0.5))))

    def read_byte(self, register: int) -> int:
        return self.bus.read_byte_data(self.address, register)

    def write_byte(self, register: int, value: int) -> None:
        self.bus.write_byte_data(self.address, register, value & 0xFF)

    def set_pulse_us(self, channel: int, pulse_us: int) -> int:
        ticks = pulse_us_to_ticks(pulse_us, self.frequency_hz)
        base = LED0_ON_L + (4 * channel)
        self.bus.write_i2c_block_data(
            self.address,
            base,
            [0x00, 0x00, ticks & 0xFF, (ticks >> 8) & 0x0F],
        )
        return ticks

    def release(self, channel: int) -> None:
        base = LED0_ON_L + (4 * channel)
        self.bus.write_i2c_block_data(self.address, base, [0x00, 0x00, 0x00, 0x00])

    def close(self) -> None:
        self.bus.close()


def pulse_us_to_ticks(pulse_us: int, frequency_hz: int) -> int:
    period_us = 1_000_000.0 / frequency_hz
    return max(0, min(4095, int((pulse_us / period_us) * 4096)))


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Minimal PCA9685 channel 0 servo pulse test."
    )
    parser.add_argument("--bus", type=int, default=DEFAULT_BUS, help="Linux I2C bus number")
    parser.add_argument("--address", type=lambda value: int(value, 0), default=DEFAULT_ADDRESS)
    parser.add_argument("--frequency", type=int, default=DEFAULT_FREQUENCY)
    parser.add_argument("--hold", type=float, default=DEFAULT_HOLD_SECONDS)
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    pca = None

    try:
        pca = MinimalPCA9685(args.bus, args.address, args.frequency)
        print(
            f"Connected to PCA9685 on /dev/i2c-{args.bus}, "
            f"address=0x{args.address:02x}, channel={DEFAULT_CHANNEL}"
        )

        for pulse_us in (1500, 1000, 2000, 1500):
            ticks = pca.set_pulse_us(DEFAULT_CHANNEL, pulse_us)
            print(
                f"channel={DEFAULT_CHANNEL} pulse_us={pulse_us} "
                f"ticks={ticks} hold={args.hold}s"
            )
            time.sleep(args.hold)
    except KeyboardInterrupt:
        print("Interrupted by user")
        return 130
    except OSError as exc:
        print(f"I2C communication failed: {exc}")
        return 1
    except Exception as exc:
        print(f"Minimal servo test failed: {exc}")
        return 1
    finally:
        if pca is not None:
            try:
                pca.release(DEFAULT_CHANNEL)
            finally:
                pca.close()

    print("Minimal channel 0 test completed.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
