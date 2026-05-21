"""Utilities for selecting and encoding trash snapshot images.

Phase 5.2A keeps the first implementation intentionally small:
collect a short burst of RGB frames around a confirmed trash event, select
the middle frame, and encode it as JPEG bytes. S3 upload is handled later by
the MQTT/media upload layer.
"""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
from typing import Iterable, Optional

import cv2
import numpy as np


@dataclass(frozen=True)
class SnapshotFrame:
    """One RGB/BGR image captured near a trash confirmation event."""

    image: np.ndarray
    stamp_sec: float


@dataclass(frozen=True)
class BoundingBox2D:
    """Pixel-space bounding box for crop generation."""

    x1: int
    y1: int
    x2: int
    y2: int

    @property
    def width(self) -> int:
        return max(0, self.x2 - self.x1)

    @property
    def height(self) -> int:
        return max(0, self.y2 - self.y1)

    @property
    def center(self) -> tuple[float, float]:
        return ((self.x1 + self.x2) / 2.0, (self.y1 + self.y2) / 2.0)

    def as_dict(self) -> dict[str, int]:
        return {"x1": self.x1, "y1": self.y1, "x2": self.x2, "y2": self.y2}


@dataclass(frozen=True)
class SnapshotCaptureConfig:
    """Configuration for a short snapshot burst."""

    burst_size: int = 3
    jpeg_quality: int = 85
    snapshot_dir: str = "/tmp/trashbot_snapshots"
    save_debug_image: bool = False

    def normalized_burst_size(self) -> int:
        """Return an odd burst size of at least one frame."""

        size = max(1, int(self.burst_size))
        return size if size % 2 == 1 else size + 1

    def normalized_jpeg_quality(self) -> int:
        """Clamp OpenCV JPEG quality into the valid 1..100 range."""

        return min(100, max(1, int(self.jpeg_quality)))


def select_middle_frame(frames: Iterable[SnapshotFrame]) -> Optional[SnapshotFrame]:
    """Return the middle frame from a short burst.

    The middle frame is a conservative representative image: it avoids using
    the earliest frame before the object is stable or the latest frame after
    the robot may already have moved closer or past the object.
    """

    ordered = list(frames)
    if not ordered:
        return None
    return ordered[len(ordered) // 2]


def encode_jpeg(image: np.ndarray, quality: int = 85) -> bytes:
    """Encode an OpenCV BGR image as JPEG bytes."""

    if image is None or image.size == 0:
        raise ValueError("empty image cannot be encoded")

    quality = min(100, max(1, int(quality)))
    ok, encoded = cv2.imencode(
        ".jpg",
        image,
        [int(cv2.IMWRITE_JPEG_QUALITY), quality],
    )
    if not ok:
        raise ValueError("cv2.imencode failed")
    return encoded.tobytes()


def clamp_bbox(bbox: BoundingBox2D, image_shape: tuple[int, ...]) -> BoundingBox2D:
    """Clamp a bbox to image boundaries."""

    if len(image_shape) < 2:
        raise ValueError("image_shape must include height and width")

    h, w = image_shape[:2]
    x1 = min(max(int(bbox.x1), 0), max(w - 1, 0))
    y1 = min(max(int(bbox.y1), 0), max(h - 1, 0))
    x2 = min(max(int(bbox.x2), x1 + 1), w)
    y2 = min(max(int(bbox.y2), y1 + 1), h)
    return BoundingBox2D(x1=x1, y1=y1, x2=x2, y2=y2)


def expand_bbox(
    bbox: BoundingBox2D,
    image_shape: tuple[int, ...],
    margin_ratio: float = 0.6,
    min_size: int = 320,
) -> BoundingBox2D:
    """Expand bbox with margin and a minimum crop size.

    Small trash such as cigarette butts can have a tiny bbox. The minimum crop
    size keeps the resulting service image understandable instead of producing
    a postage-stamp crop.
    """

    if len(image_shape) < 2:
        raise ValueError("image_shape must include height and width")

    h, w = image_shape[:2]
    clamped = clamp_bbox(bbox, image_shape)
    cx, cy = clamped.center

    crop_w = max(clamped.width * (1.0 + margin_ratio * 2.0), float(min_size))
    crop_h = max(clamped.height * (1.0 + margin_ratio * 2.0), float(min_size))
    crop_w = min(crop_w, float(w))
    crop_h = min(crop_h, float(h))

    x1 = int(round(cx - crop_w / 2.0))
    y1 = int(round(cy - crop_h / 2.0))
    x2 = int(round(cx + crop_w / 2.0))
    y2 = int(round(cy + crop_h / 2.0))

    if x1 < 0:
        x2 -= x1
        x1 = 0
    if y1 < 0:
        y2 -= y1
        y1 = 0
    if x2 > w:
        x1 -= x2 - w
        x2 = w
    if y2 > h:
        y1 -= y2 - h
        y2 = h

    return clamp_bbox(BoundingBox2D(x1=x1, y1=y1, x2=x2, y2=y2), image_shape)


def crop_image(image: np.ndarray, crop_bbox: BoundingBox2D) -> np.ndarray:
    """Return a copy of the image crop."""

    if image is None or image.size == 0:
        raise ValueError("empty image cannot be cropped")

    bbox = clamp_bbox(crop_bbox, image.shape)
    return image[bbox.y1:bbox.y2, bbox.x1:bbox.x2].copy()


def resize_to_square(image: np.ndarray, size: int) -> np.ndarray:
    """Pad without distortion, then resize to a fixed square output size."""

    if image is None or image.size == 0:
        raise ValueError("empty image cannot be resized")

    output_size = int(size)
    if output_size <= 0:
        return image.copy()

    h, w = image.shape[:2]
    side = max(h, w)
    top = (side - h) // 2
    bottom = side - h - top
    left = (side - w) // 2
    right = side - w - left
    squared = cv2.copyMakeBorder(
        image,
        top,
        bottom,
        left,
        right,
        cv2.BORDER_REPLICATE,
    )

    interpolation = cv2.INTER_AREA if side > output_size else cv2.INTER_CUBIC
    return cv2.resize(
        squared,
        (output_size, output_size),
        interpolation=interpolation,
    )


def draw_annotated_crop(
    crop: np.ndarray,
    object_bbox: BoundingBox2D,
    crop_bbox: BoundingBox2D,
    label: str,
    confidence: float,
) -> np.ndarray:
    """Draw bbox and label on a crop image for operator/debug review."""

    if crop is None or crop.size == 0:
        raise ValueError("empty crop cannot be annotated")

    annotated = crop.copy()
    rel = BoundingBox2D(
        x1=object_bbox.x1 - crop_bbox.x1,
        y1=object_bbox.y1 - crop_bbox.y1,
        x2=object_bbox.x2 - crop_bbox.x1,
        y2=object_bbox.y2 - crop_bbox.y1,
    )
    rel = clamp_bbox(rel, annotated.shape)

    color = (0, 255, 255)
    cv2.rectangle(annotated, (rel.x1, rel.y1), (rel.x2, rel.y2), color, 2)

    text = f"{label} {confidence:.2f}"
    (tw, th), baseline = cv2.getTextSize(text, cv2.FONT_HERSHEY_SIMPLEX, 0.6, 2)
    ty = max(rel.y1, th + 6)
    cv2.rectangle(
        annotated,
        (rel.x1, ty - th - 6),
        (min(rel.x1 + tw + 6, annotated.shape[1] - 1), ty + baseline),
        color,
        -1,
    )
    cv2.putText(
        annotated,
        text,
        (rel.x1 + 3, ty - 3),
        cv2.FONT_HERSHEY_SIMPLEX,
        0.6,
        (0, 0, 0),
        2,
    )
    return annotated


def save_jpeg_bytes(jpeg_bytes: bytes, snapshot_dir: str, filename: str) -> Path:
    """Save encoded JPEG bytes for local debugging."""

    if not jpeg_bytes:
        raise ValueError("empty jpeg bytes cannot be saved")

    directory = Path(snapshot_dir)
    directory.mkdir(parents=True, exist_ok=True)
    path = directory / filename
    path.write_bytes(jpeg_bytes)
    return path


def build_snapshot_filename(trash_id: str, stamp_sec: float) -> str:
    """Build a stable debug filename for a trash snapshot."""

    safe_trash_id = "".join(
        ch if ch.isalnum() or ch in {"_", "-"} else "_" for ch in trash_id
    )
    stamp_ms = int(stamp_sec * 1000)
    return f"{safe_trash_id}_{stamp_ms}.jpg"
