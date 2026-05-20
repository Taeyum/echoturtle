"""CLI helper for testing the trash photo presigned upload flow."""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

from trashbot_mqtt_bridge.media_uploader import (
    MediaUploadError,
    MediaUploadSettings,
    MediaUploader,
)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--image", required=True, help="JPEG image path to upload")
    parser.add_argument("--robot-id", required=True)
    args = parser.parse_args()

    image_path = Path(args.image)
    try:
        jpeg_bytes = image_path.read_bytes()
    except OSError as exc:
        print(f"image read failed: {exc}", file=sys.stderr)
        return 1

    settings = MediaUploadSettings.from_env(enabled=True)
    uploader = MediaUploader(settings)
    try:
        result = uploader.upload_jpeg(args.robot_id, jpeg_bytes)
    except MediaUploadError as exc:
        print(f"upload failed: {exc}", file=sys.stderr)
        return 1

    print(f"image_url={result.image_url}")
    print(f"object_key={result.object_key}")
    if result.expires_in is not None:
        print(f"expires_in={result.expires_in}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
