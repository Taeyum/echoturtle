import json
import socket
from dataclasses import dataclass


DEPENDENCY_INSTALL_STEPS = [
    "sudo apt update",
    "sudo apt install -y gpsd gpsd-clients python3-pip python3-dev python3-venv",
    'sudo sh -c \'printf "DEVICES=\\"/dev/ttyTHS1\\"\\nGPSD_OPTIONS=\\"-n\\"\\nUSBAUTO=\\"true\\"\\n" > /etc/default/gpsd\'',
    "sudo systemctl restart gpsd",
    "gpspipe -w",
]


@dataclass(frozen=True)
class GPSConfig:
    host: str = "127.0.0.1"
    port: int = 2947
    timeout: float = 5.0


@dataclass(frozen=True)
class GPSSample:
    sentence_type: str
    latitude: float | None = None
    longitude: float | None = None
    fix_quality: int | None = None
    satellites: int | None = None
    hdop: float | None = None
    altitude_m: float | None = None
    speed_knots: float | None = None
    speed_kph: float | None = None
    course_deg: float | None = None
    time_utc: str | None = None
    date_utc: str | None = None
    raw: str = ""


class GPSDriver:
    def __init__(self, config: GPSConfig | None = None):
        self.config = config or GPSConfig()
        self._sock = None
        self._file = None
        self._last_sky = {}

    def setup(self):
        if self._sock is not None:
            return

        self._sock = socket.create_connection(
            (self.config.host, self.config.port),
            timeout=self.config.timeout,
        )
        self._sock.settimeout(self.config.timeout)
        self._file = self._sock.makefile("r", encoding="utf-8", newline="\n")
        self._send('?WATCH={"enable":true,"json":true}\n')
        self._last_sky = {}

    def _send(self, message: str):
        self._sock.sendall(message.encode("utf-8"))

    def read_sample(self) -> GPSSample:
        self.setup()

        while True:
            try:
                line = self._file.readline()
            except socket.timeout as exc:
                raise TimeoutError(
                    f"No gpsd TPV/SKY report received from {self.config.host}:{self.config.port} "
                    f"within {self.config.timeout} second(s)"
                ) from exc

            if not line:
                raise ConnectionError("gpsd connection closed")

            message = json.loads(line)
            message_class = message.get("class")
            if message_class == "SKY":
                self._last_sky = message
                return self._parse_sky(message)
            if message_class == "TPV":
                return self._parse_tpv(message)

    def cleanup(self):
        if self._sock is None:
            return

        try:
            self._send('?WATCH={"enable":false}\n')
        except OSError:
            pass

        try:
            self._file.close()
        except Exception:
            pass

        try:
            self._sock.close()
        except Exception:
            pass

        self._file = None
        self._sock = None
        self._last_sky = {}

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()

    def _parse_tpv(self, message: dict) -> GPSSample:
        satellites = self._extract_satellites_used(self._last_sky)
        hdop = self._last_sky.get("hdop")
        speed_mps = message.get("speed")
        track = message.get("track")
        mode = message.get("mode")
        return GPSSample(
            sentence_type="TPV",
            latitude=message.get("lat"),
            longitude=message.get("lon"),
            fix_quality=_map_mode_to_fix_quality(mode),
            satellites=satellites,
            hdop=hdop,
            altitude_m=message.get("altMSL", message.get("alt")),
            speed_knots=(speed_mps / 0.514444) if speed_mps is not None else None,
            speed_kph=(speed_mps * 3.6) if speed_mps is not None else None,
            course_deg=track,
            time_utc=message.get("time"),
            raw=json.dumps(message, separators=(",", ":"), ensure_ascii=True),
        )

    def _parse_sky(self, message: dict) -> GPSSample:
        return GPSSample(
            sentence_type="SKY",
            fix_quality=None,
            satellites=self._extract_satellites_used(message),
            hdop=message.get("hdop"),
            raw=json.dumps(message, separators=(",", ":"), ensure_ascii=True),
        )

    @staticmethod
    def _extract_satellites_used(message: dict) -> int | None:
        satellites = message.get("satellites")
        if not satellites:
            return None
        return sum(1 for sat in satellites if sat.get("used"))


def _map_mode_to_fix_quality(mode: int | None) -> int | None:
    if mode is None:
        return None
    if mode <= 1:
        return 0
    if mode == 2:
        return 2
    return 3
