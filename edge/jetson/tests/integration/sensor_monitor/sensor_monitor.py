import argparse
import multiprocessing as mp
import os
import subprocess
import sys
import time
from dataclasses import dataclass
from queue import Empty

# Allow direct script execution from anywhere, including `sudo .../python path/to/script.py`.
sys.path.insert(0, os.path.join(os.path.dirname(__file__), "../../../.."))

from jetson.configs.hardware.pins import HARDWARE_PINS
from jetson.libs.control.drivers.encoder import DualMotorEncoderDriver
from jetson.libs.control.drivers.gps import GPSConfig, GPSDriver

try:
    from jetson.libs.control.drivers.bno085 import BNO085Config, BNO085Driver
except ModuleNotFoundError:
    BNO085Config = None
    BNO085Driver = None


@dataclass
class MonitorState:
    encoder: dict
    imu: dict
    gps: dict

    def update(self, key, value):
        setattr(self, key, value)

    def snapshot(self):
        return {
            "encoder": dict(self.encoder),
            "imu": dict(self.imu),
            "gps": dict(self.gps),
        }


class QueuePublisher:
    def __init__(self, queue):
        self.queue = queue

    def update(self, key, value):
        self.queue.put((key, value))


def parse_int(value: str) -> int:
    return int(value, 0)


def parse_args():
    imu = HARDWARE_PINS.imu
    parser = argparse.ArgumentParser(description="Show encoder, IMU, and GPS status in one console.")
    parser.add_argument("--rate", type=float, default=5.0, help="Screen refresh rate in Hz (default: 5.0)")
    parser.add_argument("--encoder-interval", type=float, default=0.05)
    parser.add_argument("--imu-rate", type=float, default=10.0)
    parser.add_argument("--gps-host", default="127.0.0.1")
    parser.add_argument("--gps-port", type=int, default=2947)
    parser.add_argument("--gps-timeout", type=float, default=2.0)
    parser.add_argument("--imu-interface", choices=("i2c", "uart"), default=imu.interface)
    parser.add_argument("--imu-bus", type=int, default=imu.linux_bus)
    parser.add_argument("--imu-address", type=parse_int, default=imu.i2c_address)
    parser.add_argument("--imu-uart-port", default="/dev/ttyTHS1")
    parser.add_argument("--imu-baud", type=int, default=3000000)
    parser.add_argument("--no-encoder", action="store_true")
    parser.add_argument("--no-imu", action="store_true")
    parser.add_argument("--no-gps", action="store_true")
    parser.add_argument(
        "--no-start-gpsd",
        action="store_true",
        help="Do not try to start gpsd automatically when the GPS connection is refused.",
    )
    parser.add_argument("--poll-encoder", action="store_true")
    return parser.parse_args()


def format_vec(value, digits=3):
    if value is None:
        return "-"
    return f"({value[0]: .{digits}f}, {value[1]: .{digits}f}, {value[2]: .{digits}f})"


def format_quat(value):
    if value is None:
        return "-"
    return f"({value[0]: .3f}, {value[1]: .3f}, {value[2]: .3f}, {value[3]: .3f})"


def format_float(value, digits=6):
    if value is None:
        return "-"
    return f"{value:.{digits}f}"


def format_fix(value):
    if value in (None, 0):
        return "no-fix"
    if value == 2:
        return "2d"
    if value == 3:
        return "3d"
    return str(value)


def format_state(state):
    if state is None:
        return "--"
    return f"{state:02b}"


def encoder_worker(state, args, stop_event):
    prev_left = 0
    prev_right = 0
    prev_time = time.monotonic()
    try:
        with DualMotorEncoderDriver() as driver:
            while not stop_event.is_set():
                if args.poll_encoder:
                    driver.poll()
                left_snapshot, right_snapshot = driver.get_snapshots()
                left_count, left_raw_state, left_invalid = left_snapshot
                right_count, right_raw_state, right_invalid = right_snapshot
                now = time.monotonic()
                elapsed = max(now - prev_time, 1e-6)
                left_delta = left_count - prev_left
                right_delta = right_count - prev_right
                state.update(
                    "encoder",
                    {
                        "ok": True,
                        "left_count": left_count,
                        "left_delta": left_delta,
                        "left_cps": left_delta / elapsed,
                        "left_state": left_raw_state,
                        "left_invalid": left_invalid,
                        "right_count": right_count,
                        "right_delta": right_delta,
                        "right_cps": right_delta / elapsed,
                        "right_state": right_raw_state,
                        "right_invalid": right_invalid,
                    },
                )
                prev_left = left_count
                prev_right = right_count
                prev_time = now
                stop_event.wait(args.encoder_interval)
    except Exception as exc:
        state.update("encoder", {"ok": False, "error": f"{type(exc).__name__}: {exc}"})


def imu_worker(state, args, stop_event):
    if BNO085Config is None or BNO085Driver is None:
        state.update("imu", {"ok": False, "error": "BNO085 dependencies unavailable"})
        return

    interval = 1.0 / max(args.imu_rate, 0.1)
    config = BNO085Config(
        interface=args.imu_interface,
        bus=args.imu_bus,
        address=args.imu_address,
        uart_port=args.imu_uart_port,
        baud=args.imu_baud,
    )
    try:
        with BNO085Driver(config=config) as driver:
            while not stop_event.is_set():
                sample = driver.read_sample()
                state.update(
                    "imu",
                    {
                        "ok": True,
                        "accel": sample.acceleration,
                        "gyro": sample.gyro,
                        "mag": sample.magnetic,
                        "quat": sample.quaternion,
                    },
                )
                stop_event.wait(interval)
    except Exception as exc:
        state.update("imu", {"ok": False, "error": f"{type(exc).__name__}: {exc}"})


def try_start_gpsd(state):
    state.update("gps", {"ok": False, "error": "gpsd not reachable; trying systemctl start gpsd"})
    try:
        result = subprocess.run(
            ["systemctl", "start", "gpsd"],
            check=False,
            capture_output=True,
            text=True,
            timeout=5.0,
        )
    except Exception as exc:
        state.update("gps", {"ok": False, "error": f"gpsd auto-start failed: {type(exc).__name__}: {exc}"})
        return False

    if result.returncode == 0:
        state.update("gps", {"ok": False, "error": "gpsd started; waiting for data"})
        return True

    detail = (result.stderr or result.stdout or "").strip()
    if detail:
        detail = f": {detail}"
    state.update("gps", {"ok": False, "error": f"gpsd auto-start failed{detail}"})
    return False


def gps_worker(state, args, stop_event):
    config = GPSConfig(host=args.gps_host, port=args.gps_port, timeout=args.gps_timeout)
    start_attempted = False

    while not stop_event.is_set():
        try:
            with GPSDriver(config=config) as driver:
                state.update("gps", {"ok": False, "error": "connected to gpsd; waiting for data"})
                while not stop_event.is_set():
                    try:
                        sample = driver.read_sample()
                    except TimeoutError:
                        state.update("gps", {"ok": False, "error": "waiting for gpsd data"})
                        continue
                    state.update(
                        "gps",
                        {
                            "ok": True,
                            "fix": sample.fix_quality,
                            "lat": sample.latitude,
                            "lon": sample.longitude,
                            "sats": sample.satellites,
                            "hdop": sample.hdop,
                            "alt_m": sample.altitude_m,
                            "speed_kph": sample.speed_kph,
                            "course_deg": sample.course_deg,
                            "utc": sample.time_utc,
                        },
                    )
        except ConnectionRefusedError:
            if args.no_start_gpsd or start_attempted:
                state.update("gps", {"ok": False, "error": "gpsd connection refused"})
            else:
                start_attempted = True
                try_start_gpsd(state)
            stop_event.wait(1.0)
        except Exception as exc:
            state.update("gps", {"ok": False, "error": f"{type(exc).__name__}: {exc}"})
            stop_event.wait(1.0)


def sensor_status(value):
    if not value:
        return "starting..."
    if not value.get("ok"):
        return value.get("error", "error")
    return "ok"


def render(snapshot):
    stamp = time.strftime("%H:%M:%S")
    encoder = snapshot["encoder"]
    imu = snapshot["imu"]
    gps = snapshot["gps"]

    lines = [
        "\033[2J\033[H",
        f"sensor monitor [{stamp}]  Ctrl-C to stop",
        "",
        f"ENCODER: {sensor_status(encoder)}",
    ]
    if encoder.get("ok"):
        lines.extend(
            [
                (
                    f"  L count={encoder['left_count']:8d} delta={encoder['left_delta']:5d} "
                    f"cps={encoder['left_cps']:8.1f} state={format_state(encoder['left_state'])} "
                    f"invalid={encoder['left_invalid']:5d}"
                ),
                (
                    f"  R count={encoder['right_count']:8d} delta={encoder['right_delta']:5d} "
                    f"cps={encoder['right_cps']:8.1f} state={format_state(encoder['right_state'])} "
                    f"invalid={encoder['right_invalid']:5d}"
                ),
            ]
        )

    lines.extend(["", f"IMU: {sensor_status(imu)}"])
    if imu.get("ok"):
        lines.extend(
            [
                f"  accel={format_vec(imu['accel'])}",
                f"  gyro ={format_vec(imu['gyro'])}",
                f"  mag  ={format_vec(imu['mag'])}",
                f"  quat ={format_quat(imu['quat'])}",
            ]
        )

    lines.extend(["", f"GPS: {sensor_status(gps)}"])
    if gps.get("ok"):
        lines.append(
            "  "
            f"fix={format_fix(gps['fix'])} "
            f"lat={format_float(gps['lat'])} lon={format_float(gps['lon'])} "
            f"sats={gps['sats'] if gps['sats'] is not None else '-'} "
            f"hdop={gps['hdop'] if gps['hdop'] is not None else '-'}"
        )
        lines.append(
            "  "
            f"alt_m={format_float(gps['alt_m'], 1)} "
            f"speed_kph={format_float(gps['speed_kph'], 2)} "
            f"course_deg={format_float(gps['course_deg'], 1)} "
            f"utc={gps['utc'] if gps['utc'] is not None else '-'}"
        )

    return "\n".join(lines)


def process_entry(target, queue, args, stop_event):
    target(QueuePublisher(queue), args, stop_event)


def start_process(target, queue, args, stop_event):
    process = mp.Process(target=process_entry, args=(target, queue, args, stop_event), daemon=True)
    process.start()
    return process


def drain_updates(state, queue):
    while True:
        try:
            key, value = queue.get_nowait()
        except Empty:
            return
        state.update(key, value)


def main():
    args = parse_args()
    state = MonitorState(encoder={}, imu={}, gps={})
    stop_event = mp.Event()
    queue = mp.Queue()
    processes = []

    if args.no_imu:
        state.update("imu", {"ok": False, "error": "disabled"})
    else:
        processes.append(start_process(imu_worker, queue, args, stop_event))

    if args.no_encoder:
        state.update("encoder", {"ok": False, "error": "disabled"})
    else:
        processes.append(start_process(encoder_worker, queue, args, stop_event))

    if args.no_gps:
        state.update("gps", {"ok": False, "error": "disabled"})
    else:
        processes.append(start_process(gps_worker, queue, args, stop_event))

    interval = 1.0 / max(args.rate, 0.1)
    try:
        while True:
            drain_updates(state, queue)
            print(render(state.snapshot()), end="", flush=True)
            time.sleep(interval)
    except KeyboardInterrupt:
        stop_event.set()
        print("\nstopped by user")
    finally:
        stop_event.set()
        for process in processes:
            process.join(timeout=1.0)
            if process.is_alive():
                process.terminate()
                process.join(timeout=1.0)


if __name__ == "__main__":
    main()
