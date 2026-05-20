#!/usr/bin/env python3
"""Capture RGB snapshots when a trash object is confirmed.

This node is the ROS2 integration layer for ``trash_snapshot.py``. It listens to
the RealSense color image stream and ``/confirmed_trash`` events, captures a
short burst of frames after each confirmed trash event, selects the middle
frame, encodes it as JPEG, and optionally saves it for local debugging.
"""

from __future__ import annotations

import json
import sys
from dataclasses import dataclass, field
from typing import Dict, List, Optional

import rclpy
from cv_bridge import CvBridge
from rclpy.node import Node
from sensor_msgs.msg import Image
from std_msgs.msg import String
from vision_msgs.msg import Detection3D, Detection3DArray

from trashbot_perception.trash_snapshot import (
    BoundingBox2D,
    SnapshotCaptureConfig,
    SnapshotFrame,
    build_snapshot_filename,
    crop_image,
    draw_annotated_crop,
    encode_jpeg,
    expand_bbox,
    resize_to_square,
    save_jpeg_bytes,
    select_middle_frame,
)


DEFAULT_COLOR_TOPIC = "/camera/camera/color/image_raw"
DEFAULT_CONFIRMED_TOPIC = "/confirmed_trash"
DEFAULT_DETECTION_2D_TOPIC = "/detected_objects_2d"
DEFAULT_OUTPUT_TOPIC = "/trash_snapshots"
DEFAULT_BURST_SIZE = 3
DEFAULT_JPEG_QUALITY = 85
DEFAULT_SNAPSHOT_DIR = "/tmp/trashbot_snapshots"
DEFAULT_SAVE_DEBUG_IMAGE = True
DEFAULT_PENDING_TIMEOUT_SEC = 3.0
DEFAULT_CROP_MARGIN_RATIO = 0.6
DEFAULT_MIN_CROP_SIZE = 320
DEFAULT_OUTPUT_IMAGE_SIZE = 320

TRASH_TYPE_ALIASES = {
    "BOTTLE_CAP": {"bottle_cap", "cap"},
    "CIGARETTE_BUTT": {"cigarette", "cigarette_butt"},
    "PLASTIC_BOTTLE": {"plastic_bottle", "bottle"},
    "PLASTIC_CONTAINER": {"plastic_container", "container"},
    "CAN": {"can"},
}


@dataclass
class ConfirmedTrashSnapshotRequest:
    """One pending snapshot request for a confirmed trash object."""

    trash_id: str
    trash_type: str
    confidence: float
    position: Dict[str, float]
    confirmed_stamp_sec: float
    frames: List[SnapshotFrame] = field(default_factory=list)


@dataclass(frozen=True)
class Detection2D:
    """Latest 2D detection metadata from the RealSense YOLO node."""

    class_name: str
    confidence: float
    bbox: BoundingBox2D
    stamp_sec: float
    position: Dict[str, float]
    performance: Dict[str, float] = field(default_factory=dict)


class TrashSnapshotRecorder(Node):
    """Record a short RGB burst when ``/confirmed_trash`` is published."""

    def __init__(self) -> None:
        super().__init__("trash_snapshot_recorder")

        self.declare_parameter("color_topic", DEFAULT_COLOR_TOPIC)
        self.declare_parameter("confirmed_topic", DEFAULT_CONFIRMED_TOPIC)
        self.declare_parameter("detection_2d_topic", DEFAULT_DETECTION_2D_TOPIC)
        self.declare_parameter("output_topic", DEFAULT_OUTPUT_TOPIC)
        self.declare_parameter("burst_size", DEFAULT_BURST_SIZE)
        self.declare_parameter("jpeg_quality", DEFAULT_JPEG_QUALITY)
        self.declare_parameter("snapshot_dir", DEFAULT_SNAPSHOT_DIR)
        self.declare_parameter("save_debug_image", DEFAULT_SAVE_DEBUG_IMAGE)
        self.declare_parameter("pending_timeout_sec", DEFAULT_PENDING_TIMEOUT_SEC)
        self.declare_parameter("crop_margin_ratio", DEFAULT_CROP_MARGIN_RATIO)
        self.declare_parameter("min_crop_size", DEFAULT_MIN_CROP_SIZE)
        self.declare_parameter("output_image_size", DEFAULT_OUTPUT_IMAGE_SIZE)

        self.color_topic = self._string_param("color_topic")
        self.confirmed_topic = self._string_param("confirmed_topic")
        self.detection_2d_topic = self._string_param("detection_2d_topic")
        self.output_topic = self._string_param("output_topic")
        self.pending_timeout_sec = self._float_param("pending_timeout_sec")
        self.crop_margin_ratio = self._float_param("crop_margin_ratio")
        self.min_crop_size = self._int_param("min_crop_size")
        self.output_image_size = self._int_param("output_image_size")
        self.config = SnapshotCaptureConfig(
            burst_size=self._int_param("burst_size"),
            jpeg_quality=self._int_param("jpeg_quality"),
            snapshot_dir=self._string_param("snapshot_dir"),
            save_debug_image=self._bool_param("save_debug_image"),
        )

        self.bridge = CvBridge()
        self.pending: Dict[str, ConfirmedTrashSnapshotRequest] = {}
        self.completed_trash_ids = set()
        self.latest_detections_2d: List[Detection2D] = []
        self.latest_detection_performance: Dict[str, float] = {}

        self.image_sub = self.create_subscription(
            Image, self.color_topic, self._on_image, 10
        )
        self.confirmed_sub = self.create_subscription(
            Detection3DArray, self.confirmed_topic, self._on_confirmed_trash, 10
        )
        self.detection_2d_sub = self.create_subscription(
            String, self.detection_2d_topic, self._on_detection_2d, 10
        )
        self.snapshot_pub = self.create_publisher(String, self.output_topic, 10)
        self.cleanup_timer = self.create_timer(1.0, self._cleanup_expired_requests)

        self.get_logger().info(
            "trash_snapshot_recorder 시작: "
            f"{self.confirmed_topic} + {self.color_topic} -> {self.output_topic} "
            f"(burst={self.config.normalized_burst_size()}, "
            f"quality={self.config.normalized_jpeg_quality()}, "
            f"save_debug={self.config.save_debug_image}, "
            f"dir={self.config.snapshot_dir}, "
            f"detection_2d={self.detection_2d_topic}, "
            f"output_size={self.output_image_size})"
        )

    def _on_detection_2d(self, msg: String) -> None:
        try:
            event = json.loads(msg.data)
        except json.JSONDecodeError as exc:
            self.get_logger().warn(f"2D detection metadata 파싱 실패: {exc}")
            return

        stamp_sec = float(event.get("stamp_sec") or self._now_sec())
        performance = self._parse_performance(event.get("performance"))
        self.latest_detection_performance = performance
        parsed: List[Detection2D] = []
        for item in event.get("detections", []):
            bbox_data = item.get("bbox") or {}
            try:
                bbox = BoundingBox2D(
                    x1=int(bbox_data["x1"]),
                    y1=int(bbox_data["y1"]),
                    x2=int(bbox_data["x2"]),
                    y2=int(bbox_data["y2"]),
                )
                parsed.append(
                    Detection2D(
                        class_name=str(item.get("class_name", "")),
                        confidence=float(item.get("confidence", 0.0)),
                        bbox=bbox,
                        stamp_sec=stamp_sec,
                        position=item.get("position") or {},
                        performance=performance,
                    )
                )
            except (KeyError, TypeError, ValueError) as exc:
                self.get_logger().debug(f"2D detection 항목 무시: {exc}")

        self.latest_detections_2d = parsed

    def _on_confirmed_trash(self, msg: Detection3DArray) -> None:
        if not msg.detections:
            return

        confirmed_stamp = self._stamp_to_sec(msg.header.stamp)
        if confirmed_stamp <= 0.0:
            confirmed_stamp = self._now_sec()

        for det in msg.detections:
            request = self._parse_confirmed_detection(det, confirmed_stamp)
            if request is None:
                continue
            if request.trash_id in self.completed_trash_ids:
                self.get_logger().debug(
                    f"snapshot 요청 무시: 이미 저장한 trash_id={request.trash_id}"
                )
                continue
            if request.trash_id in self.pending:
                self.get_logger().debug(
                    f"snapshot 요청 무시: 이미 대기 중 trash_id={request.trash_id}"
                )
                continue

            self.pending[request.trash_id] = request
            self.get_logger().info(
                "snapshot capture 대기: "
                f"trash_id={request.trash_id} type={request.trash_type} "
                f"conf={request.confidence:.3f}"
            )

    def _on_image(self, msg: Image) -> None:
        if not self.pending:
            return

        try:
            image = self.bridge.imgmsg_to_cv2(msg, desired_encoding="bgr8")
        except Exception as exc:
            self.get_logger().warn(f"RGB image 변환 실패: {exc}")
            return

        stamp_sec = self._stamp_to_sec(msg.header.stamp)
        if stamp_sec <= 0.0:
            stamp_sec = self._now_sec()

        frame = SnapshotFrame(image=image.copy(), stamp_sec=stamp_sec)
        target_size = self.config.normalized_burst_size()

        completed_ids: List[str] = []
        for trash_id, request in self.pending.items():
            request.frames.append(frame)
            if len(request.frames) >= target_size:
                self._finalize_snapshot(request)
                completed_ids.append(trash_id)

        for trash_id in completed_ids:
            self.pending.pop(trash_id, None)
            self.completed_trash_ids.add(trash_id)

    def _finalize_snapshot(self, request: ConfirmedTrashSnapshotRequest) -> None:
        selected = select_middle_frame(request.frames)
        if selected is None:
            self.get_logger().warn(
                f"snapshot 저장 실패: 선택 가능한 frame 없음 trash_id={request.trash_id}"
            )
            return

        try:
            jpeg_bytes = encode_jpeg(
                selected.image,
                quality=self.config.normalized_jpeg_quality(),
            )
        except ValueError as exc:
            self.get_logger().warn(
                f"snapshot JPEG encode 실패: trash_id={request.trash_id} error={exc}"
            )
            return

        filename = build_snapshot_filename(request.trash_id, selected.stamp_sec)
        saved_path: Optional[str] = None
        if self.config.save_debug_image:
            try:
                saved_path = str(
                    save_jpeg_bytes(jpeg_bytes, self.config.snapshot_dir, filename)
                )
            except ValueError as exc:
                self.get_logger().warn(
                    f"snapshot debug 저장 실패: trash_id={request.trash_id} error={exc}"
                )

        matched_detection = self._select_crop_detection(request)
        detection_performance = (
            matched_detection.performance
            if matched_detection is not None
            else self.latest_detection_performance
        )
        service_crop_path: Optional[str] = None
        annotated_crop_path: Optional[str] = None
        crop_bbox = None
        object_bbox = None
        crop_image_size = None
        if matched_detection is not None and self.config.save_debug_image:
            try:
                expanded = expand_bbox(
                    matched_detection.bbox,
                    selected.image.shape,
                    margin_ratio=self.crop_margin_ratio,
                    min_size=self.min_crop_size,
                )
                raw_service_crop = crop_image(selected.image, expanded)
                raw_annotated_crop = draw_annotated_crop(
                    raw_service_crop,
                    object_bbox=matched_detection.bbox,
                    crop_bbox=expanded,
                    label=matched_detection.class_name,
                    confidence=matched_detection.confidence,
                )
                service_crop = resize_to_square(
                    raw_service_crop,
                    self.output_image_size,
                )
                annotated_crop = resize_to_square(
                    raw_annotated_crop,
                    self.output_image_size,
                )
                service_crop_path = str(save_jpeg_bytes(
                    encode_jpeg(service_crop, self.config.normalized_jpeg_quality()),
                    self.config.snapshot_dir,
                    self._variant_filename(filename, "service_crop"),
                ))
                annotated_crop_path = str(save_jpeg_bytes(
                    encode_jpeg(annotated_crop, self.config.normalized_jpeg_quality()),
                    self.config.snapshot_dir,
                    self._variant_filename(filename, "debug_crop_annotated"),
                ))
                crop_bbox = expanded.as_dict()
                object_bbox = matched_detection.bbox.as_dict()
                crop_image_size = {
                    "width": int(service_crop.shape[1]),
                    "height": int(service_crop.shape[0]),
                }
            except ValueError as exc:
                self.get_logger().warn(
                    f"snapshot crop 저장 실패: trash_id={request.trash_id} error={exc}"
                )

        event = {
            "trash_id": request.trash_id,
            "trash_type": request.trash_type,
            "confidence": request.confidence,
            "position": request.position,
            "confirmed_stamp_sec": request.confirmed_stamp_sec,
            "captured_stamp_sec": selected.stamp_sec,
            "jpeg_size_bytes": len(jpeg_bytes),
            "debug_image_path": saved_path,
            "service_crop_path": service_crop_path,
            "debug_annotated_crop_path": annotated_crop_path,
            "crop_bbox": crop_bbox,
            "object_bbox": object_bbox,
            "detection_performance": detection_performance or None,
            "crop_image_size": crop_image_size,
            "source_image_size": {
                "width": int(selected.image.shape[1]),
                "height": int(selected.image.shape[0]),
            },
            "image_topic": self.color_topic,
        }
        self.snapshot_pub.publish(String(data=json.dumps(event, ensure_ascii=False)))

        path_text = saved_path if saved_path else "(debug 저장 비활성화)"
        perf_text = self._format_performance_for_log(detection_performance)
        self.get_logger().info(
            "snapshot capture 완료: "
            f"trash_id={request.trash_id} type={request.trash_type} "
            f"jpeg={len(jpeg_bytes)}B path={path_text} "
            f"service_crop={service_crop_path or '(없음)'}"
            f" crop_size={self._format_image_size(crop_image_size)}"
            f"{perf_text}"
        )

    def _cleanup_expired_requests(self) -> None:
        if not self.pending:
            return

        now = self._now_sec()
        expired = [
            trash_id
            for trash_id, request in self.pending.items()
            if now - request.confirmed_stamp_sec > self.pending_timeout_sec
        ]
        for trash_id in expired:
            request = self.pending.pop(trash_id)
            self.get_logger().warn(
                "snapshot capture 만료: "
                f"trash_id={trash_id} collected={len(request.frames)}"
            )

    def _parse_confirmed_detection(
        self,
        det: Detection3D,
        confirmed_stamp_sec: float,
    ) -> Optional[ConfirmedTrashSnapshotRequest]:
        if not det.results:
            self.get_logger().warn("snapshot 요청 무시: detection result 없음")
            return None

        hyp = det.results[0].hypothesis
        class_id = hyp.class_id
        if ":" not in class_id:
            self.get_logger().warn(
                f"snapshot 요청 무시: class_id 형식 오류 class_id={class_id}"
            )
            return None

        trash_type, trash_id = class_id.split(":", 1)
        if not trash_type or not trash_id:
            self.get_logger().warn(
                f"snapshot 요청 무시: class_id 값 누락 class_id={class_id}"
            )
            return None

        position = det.bbox.center.position
        return ConfirmedTrashSnapshotRequest(
            trash_id=trash_id,
            trash_type=trash_type,
            confidence=float(hyp.score),
            position={
                "x": float(position.x),
                "y": float(position.y),
                "z": float(position.z),
            },
            confirmed_stamp_sec=confirmed_stamp_sec,
        )

    def _select_crop_detection(
        self,
        request: ConfirmedTrashSnapshotRequest,
    ) -> Optional[Detection2D]:
        candidates = [
            detection
            for detection in self.latest_detections_2d
            if self._class_matches(request.trash_type, detection.class_name)
        ]
        if not candidates:
            return None

        return max(candidates, key=lambda detection: detection.confidence)

    def _class_matches(self, trash_type: str, class_name: str) -> bool:
        expected = self._normalize_class_name(trash_type)
        observed = self._normalize_class_name(class_name)
        aliases = {
            self._normalize_class_name(alias)
            for alias in TRASH_TYPE_ALIASES.get(trash_type.upper(), set())
        }
        return observed == expected or observed in aliases

    def _normalize_class_name(self, value: str) -> str:
        return value.strip().lower().replace("-", "_").replace(" ", "_")

    def _parse_performance(self, value) -> Dict[str, float]:
        if not isinstance(value, dict):
            return {}

        parsed: Dict[str, float] = {}
        for key in (
            "fps",
            "frame_ms",
            "preprocess_ms",
            "inference_ms",
            "postprocess_ms",
            "detections_total",
            "detections_published",
        ):
            try:
                parsed[key] = float(value[key])
            except (KeyError, TypeError, ValueError):
                continue
        return parsed

    def _format_performance_for_log(self, performance: Dict[str, float]) -> str:
        if not performance:
            return ""

        parts = []
        if "fps" in performance:
            parts.append(f"fps={performance['fps']:.1f}")
        if "frame_ms" in performance:
            parts.append(f"frame={performance['frame_ms']:.1f}ms")
        if "inference_ms" in performance:
            parts.append(f"infer={performance['inference_ms']:.1f}ms")
        if not parts:
            return ""
        return " " + " ".join(parts)

    def _format_image_size(self, size: Optional[Dict[str, int]]) -> str:
        if not size:
            return "(없음)"
        return f"{size.get('width', 0)}x{size.get('height', 0)}"

    def _variant_filename(self, filename: str, variant: str) -> str:
        path = filename.rsplit(".", 1)
        if len(path) == 2:
            return f"{path[0]}_{variant}.{path[1]}"
        return f"{filename}_{variant}.jpg"

    def _string_param(self, name: str) -> str:
        return self.get_parameter(name).get_parameter_value().string_value

    def _int_param(self, name: str) -> int:
        return self.get_parameter(name).get_parameter_value().integer_value

    def _float_param(self, name: str) -> float:
        return self.get_parameter(name).get_parameter_value().double_value

    def _bool_param(self, name: str) -> bool:
        return self.get_parameter(name).get_parameter_value().bool_value

    def _stamp_to_sec(self, stamp) -> float:
        return float(stamp.sec) + float(stamp.nanosec) / 1_000_000_000.0

    def _now_sec(self) -> float:
        return self.get_clock().now().nanoseconds / 1_000_000_000.0


def main() -> int:
    rclpy.init()
    try:
        node = TrashSnapshotRecorder()
    except Exception as e:
        print(f"[trash_snapshot_recorder] 시작 실패: {e}", file=sys.stderr)
        rclpy.shutdown()
        return 1

    try:
        rclpy.spin(node)
    except KeyboardInterrupt:
        pass
    finally:
        node.destroy_node()
        rclpy.try_shutdown()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
