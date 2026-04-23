from dataclasses import dataclass
from typing import Optional


DEPENDENCY_INSTALL_STEPS = [
    "sudo apt update",
    "sudo apt install -y python3-pip python3-dev python3-venv",
    "source .venv/bin/activate",
    "pip install --upgrade pip",
    "pip install pyserial",
]


@dataclass(frozen=True)
class GPSConfig:
    port: str = "/dev/ttyTHS1"
    baud: int = 9600
    timeout: float = 1.0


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
        self._serial = None

    def setup(self):
        if self._serial is not None:
            return

        import serial

        self._serial = serial.Serial(
            self.config.port,
            baudrate=self.config.baud,
            timeout=self.config.timeout,
        )
        self._serial.reset_input_buffer()

    def read_sample(self) -> GPSSample:
        self.setup()

        while True:
            line = self._serial.readline()
            if not line:
                raise TimeoutError(
                    f"No NMEA sentence received on {self.config.port} within {self.config.timeout} second(s)"
                )

            text = line.decode("ascii", errors="ignore").strip()
            if not text.startswith("$"):
                continue

            sample = self._parse_sentence(text)
            if sample is not None:
                return sample

    def cleanup(self):
        if self._serial is not None:
            try:
                self._serial.close()
            except Exception:
                pass
            self._serial = None

    def __enter__(self):
        self.setup()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.cleanup()

    def _parse_sentence(self, text: str) -> Optional[GPSSample]:
        body = text[1:].split("*", 1)[0]
        fields = body.split(",")
        if not fields:
            return None

        sentence_id = fields[0]
        if sentence_id.endswith("GGA"):
            return self._parse_gga(fields, text)
        if sentence_id.endswith("RMC"):
            return self._parse_rmc(fields, text)
        return None

    def _parse_gga(self, fields: list[str], raw: str) -> GPSSample:
        return GPSSample(
            sentence_type="GGA",
            latitude=_parse_lat_lon(_field(fields, 2), _field(fields, 3)),
            longitude=_parse_lat_lon(_field(fields, 4), _field(fields, 5)),
            fix_quality=_parse_int(_field(fields, 6)),
            satellites=_parse_int(_field(fields, 7)),
            hdop=_parse_float(_field(fields, 8)),
            altitude_m=_parse_float(_field(fields, 9)),
            time_utc=_parse_time(_field(fields, 1)),
            raw=raw,
        )

    def _parse_rmc(self, fields: list[str], raw: str) -> GPSSample:
        speed_knots = _parse_float(_field(fields, 7))
        return GPSSample(
            sentence_type="RMC",
            latitude=_parse_lat_lon(_field(fields, 3), _field(fields, 4)),
            longitude=_parse_lat_lon(_field(fields, 5), _field(fields, 6)),
            speed_knots=speed_knots,
            speed_kph=(speed_knots * 1.852) if speed_knots is not None else None,
            course_deg=_parse_float(_field(fields, 8)),
            time_utc=_parse_time(_field(fields, 1)),
            date_utc=_parse_date(_field(fields, 9)),
            raw=raw,
        )


def _field(fields: list[str], index: int) -> str:
    if index >= len(fields):
        return ""
    return fields[index]


def _parse_lat_lon(value: str, hemisphere: str) -> float | None:
    if not value or not hemisphere:
        return None

    try:
        raw = float(value)
    except ValueError:
        return None

    degrees = int(raw // 100)
    minutes = raw - (degrees * 100)
    decimal = degrees + minutes / 60.0
    if hemisphere in ("S", "W"):
        decimal *= -1.0
    return decimal


def _parse_int(value: str) -> int | None:
    if not value:
        return None
    try:
        return int(value)
    except ValueError:
        return None


def _parse_float(value: str) -> float | None:
    if not value:
        return None
    try:
        return float(value)
    except ValueError:
        return None


def _parse_time(value: str) -> str | None:
    if len(value) < 6:
        return None
    return f"{value[0:2]}:{value[2:4]}:{value[4:]}"


def _parse_date(value: str) -> str | None:
    if len(value) != 6:
        return None
    return f"20{value[4:6]}-{value[2:4]}-{value[0:2]}"
