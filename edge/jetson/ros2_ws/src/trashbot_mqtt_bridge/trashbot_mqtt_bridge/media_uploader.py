"""Upload trash photos through the backend presigned URL flow."""

from __future__ import annotations

import json
import os
import socket
import urllib.error
import urllib.parse
import urllib.request
from dataclasses import dataclass
from typing import Any, Dict


DEFAULT_BACKEND_BASE_URL = "https://echoturtle.kr"
DEFAULT_CONTENT_TYPE = "image/jpeg"


def _as_bool(value: str | None, default: bool = False) -> bool:
    if value is None:
        return default
    return value.strip().lower() in {"1", "true", "yes", "on"}


class MediaUploadError(RuntimeError):
    """Raised when presigned URL creation or binary upload fails."""


@dataclass(frozen=True)
class MediaUploadSettings:
    backend_base_url: str = DEFAULT_BACKEND_BASE_URL
    api_key: str = ""
    enabled: bool = False
    content_type: str = DEFAULT_CONTENT_TYPE
    request_timeout_sec: float = 5.0
    upload_timeout_sec: float = 15.0

    @classmethod
    def from_env(cls, enabled: bool | None = None) -> "MediaUploadSettings":
        return cls(
            backend_base_url=os.getenv("BACKEND_BASE_URL", DEFAULT_BACKEND_BASE_URL),
            api_key=os.getenv("IOT_API_KEY", ""),
            enabled=_as_bool(os.getenv("TRASH_PHOTO_UPLOAD_ENABLED"), False)
            if enabled is None else enabled,
            content_type=os.getenv("TRASH_PHOTO_CONTENT_TYPE", DEFAULT_CONTENT_TYPE),
            request_timeout_sec=float(os.getenv("TRASH_PHOTO_REQUEST_TIMEOUT", "5.0")),
            upload_timeout_sec=float(os.getenv("TRASH_PHOTO_UPLOAD_TIMEOUT", "15.0")),
        )


@dataclass(frozen=True)
class MediaUploadResult:
    image_url: str
    object_key: str
    expires_in: int | None = None


class MediaUploader:
    """Backend presigned URL client and S3 PUT uploader."""

    def __init__(self, settings: MediaUploadSettings) -> None:
        self.settings = settings

    def upload_jpeg(self, robot_id: str, jpeg_bytes: bytes) -> MediaUploadResult:
        if not self.settings.enabled:
            raise MediaUploadError("trash photo upload is disabled")
        if not self.settings.api_key:
            raise MediaUploadError("IOT_API_KEY is not set")
        if not jpeg_bytes:
            raise MediaUploadError("empty jpeg bytes")

        presigned = self._request_presigned(robot_id)
        self._put_object(presigned["upload_url"], jpeg_bytes)
        return MediaUploadResult(
            image_url=str(presigned["image_url"]),
            object_key=str(presigned.get("object_key", "")),
            expires_in=self._optional_int(presigned.get("expires_in")),
        )

    def _request_presigned(self, robot_id: str) -> Dict[str, Any]:
        url = f"{self._base_url()}/api/v1/iot/media/presigned"
        payload = json.dumps(
            {
                "robot_id": robot_id,
                "content_type": self.settings.content_type,
            }
        ).encode("utf-8")
        request = urllib.request.Request(
            url,
            data=payload,
            headers={
                "X-IoT-API-Key": self.settings.api_key,
                "Origin": self._origin(),
                "Content-Type": "application/json",
            },
            method="POST",
        )

        try:
            with urllib.request.urlopen(
                request,
                timeout=self.settings.request_timeout_sec,
            ) as response:
                body = response.read().decode("utf-8")
        except urllib.error.HTTPError as exc:
            raise MediaUploadError(
                f"presigned {exc.code} {self._read_error_body(exc)}"
            ) from exc
        except (urllib.error.URLError, socket.timeout, TimeoutError) as exc:
            raise MediaUploadError(f"presigned request failed: {exc}") from exc

        try:
            parsed = json.loads(body)
        except json.JSONDecodeError as exc:
            raise MediaUploadError("presigned response is not valid JSON") from exc

        for key in ("upload_url", "image_url"):
            if not parsed.get(key):
                raise MediaUploadError(f"presigned response missing {key}")
        return parsed

    def _put_object(self, upload_url: str, jpeg_bytes: bytes) -> None:
        request = urllib.request.Request(
            upload_url,
            data=jpeg_bytes,
            headers={"Content-Type": self.settings.content_type},
            method="PUT",
        )

        try:
            with urllib.request.urlopen(
                request,
                timeout=self.settings.upload_timeout_sec,
            ) as response:
                response.read()
        except urllib.error.HTTPError as exc:
            raise MediaUploadError(
                f"S3 PUT {exc.code} {self._read_error_body(exc)}"
            ) from exc
        except (urllib.error.URLError, socket.timeout, TimeoutError) as exc:
            raise MediaUploadError(f"S3 PUT failed: {exc}") from exc

    def _base_url(self) -> str:
        return self.settings.backend_base_url.rstrip("/")

    def _origin(self) -> str:
        parsed = urllib.parse.urlparse(self._base_url())
        if parsed.scheme and parsed.netloc:
            return f"{parsed.scheme}://{parsed.netloc}"
        return DEFAULT_BACKEND_BASE_URL

    @staticmethod
    def _read_error_body(exc: urllib.error.HTTPError) -> str:
        try:
            body = exc.read(512).decode("utf-8", errors="replace").strip()
        except Exception:
            body = ""
        return body or exc.reason

    @staticmethod
    def _optional_int(value: Any) -> int | None:
        try:
            return int(value)
        except (TypeError, ValueError):
            return None
