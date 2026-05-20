"""Message builders for the Eco Turtle MQTT JSON envelope."""

from __future__ import annotations

import uuid
from datetime import datetime, timedelta, timezone
from typing import Any, Dict


KST = timezone(timedelta(hours=9))

TRASH_TYPE_BY_YOLO_CLASS = {
    "cigarette": "CIGARETTE_BUTT",
    "bottle_cap": "BOTTLE_CAP",
    "plastic_bag": "PLASTIC_BAG",
    "paper": "PAPER",
    "plastic_bottle": "PLASTIC_BOTTLE",
    "can": "CAN",
    "plastic_container": "PLASTIC_CONTAINER",
    "styrofoam": "STYROFOAM",
    "glass_bottle": "GLASS_BOTTLE",
}

TRASH_CLASS_BY_TRASH_TYPE = {
    "CIGARETTE_BUTT": (0, "cigarette"),
    "BOTTLE_CAP": (1, "bottle_cap"),
    "PLASTIC_BAG": (2, "plastic_bag"),
    "PAPER": (3, "paper"),
    "PLASTIC_BOTTLE": (4, "plastic_bottle"),
    "CAN": (5, "can"),
    "PLASTIC_CONTAINER": (6, "plastic_container"),
    "STYROFOAM": (7, "styrofoam"),
    "GLASS_BOTTLE": (8, "glass_bottle"),
}

CLEANING_METHOD_BY_TRASH_TYPE = {
    "CIGARETTE_BUTT": "SUCTION",
    "BOTTLE_CAP": "SUCTION",
    "PLASTIC_BAG": "PUSH",
    "PAPER": "PUSH",
    "PLASTIC_BOTTLE": "PUSH",
    "CAN": "PUSH",
    "PLASTIC_CONTAINER": "PUSH",
    "STYROFOAM": "PUSH",
    "GLASS_BOTTLE": "PUSH",
}

UNKNOWN_TRASH_TYPE = "UNKNOWN_TRASH"
UNKNOWN_CLASS_ID = -1
UNKNOWN_CLASS_NAME = "unknown"
UNKNOWN_CLEANING_METHOD = "UNKNOWN"


def now_iso() -> str:
    """Return the current KST time in the backend-required ISO format."""

    return datetime.now(KST).isoformat(timespec="seconds")


def new_message_id() -> str:
    """Return a locally unique message id."""

    date_str = datetime.now(KST).strftime("%Y%m%d")
    return f"msg_{date_str}_{uuid.uuid4().hex[:6]}"


def robot_envelope(
    message_type: str,
    robot_id: str,
    robot_name: str,
    data: Dict[str, Any],
    timestamp: str | None = None,
) -> Dict[str, Any]:
    """Build a robot-originated MQTT envelope."""

    return {
        "message_id": new_message_id(),
        "type": message_type,
        "robot_id": robot_id,
        "robot_name": robot_name,
        "timestamp": timestamp or now_iso(),
        "data": data,
    }


def bin_envelope(
    message_type: str,
    bin_id: str,
    data: Dict[str, Any],
) -> Dict[str, Any]:
    """Build a bin-originated MQTT envelope."""

    return {
        "message_id": new_message_id(),
        "type": message_type,
        "bin_id": bin_id,
        "timestamp": now_iso(),
        "data": data,
    }


def trash_type_from_yolo(yolo_class: str) -> str:
    return TRASH_TYPE_BY_YOLO_CLASS.get(yolo_class, UNKNOWN_TRASH_TYPE)


def cleaning_method_for(trash_type: str) -> str:
    return CLEANING_METHOD_BY_TRASH_TYPE.get(
        trash_type, UNKNOWN_CLEANING_METHOD
    )


def trash_class_for(trash_type: str) -> tuple[int, str]:
    return TRASH_CLASS_BY_TRASH_TYPE.get(
        trash_type, (UNKNOWN_CLASS_ID, UNKNOWN_CLASS_NAME)
    )


def heartbeat_payload(
    robot_id: str,
    robot_name: str,
    state: str,
    plogging_id: str | None = None,
) -> Dict[str, Any]:
    data: Dict[str, Any] = {"state": state}
    if plogging_id:
        data["plogging_id"] = plogging_id

    return robot_envelope(
        "heartbeat",
        robot_id,
        robot_name,
        data,
    )


def robot_status_payload(
    robot_id: str,
    robot_name: str,
    state: str,
    plogging_id: str,
    battery_percent: float | None,
    position: Dict[str, float],
    orientation: Dict[str, float],
) -> Dict[str, Any]:
    return robot_envelope(
        "robot_status",
        robot_id,
        robot_name,
        {
            "state": state,
            "plogging_id": plogging_id,
            "battery_percent": battery_percent,
            "position": position,
            "orientation": orientation,
        },
    )


def trash_detected_payload(
    robot_id: str,
    robot_name: str,
    plogging_id: str,
    trash_id: str,
    trash_type: str,
    confidence: float,
    position: Dict[str, float],
    image_url: str | None = None,
) -> Dict[str, Any]:
    class_id, class_name = trash_class_for(trash_type)
    observed_at = now_iso()
    position_with_metadata: Dict[str, Any] = {
        "frame_id": "map",
        "x": float(position.get("x", 0.0)),
        "y": float(position.get("y", 0.0)),
        "z": float(position.get("z", 0.0)),
        "unit": "m",
    }
    data: Dict[str, Any] = {
        "trash_id": trash_id,
        "plogging_id": plogging_id,
        "class_id": class_id,
        "class_name": class_name,
        "cleaning_method": cleaning_method_for(trash_type),
        "confidence": confidence,
        "position": position_with_metadata,
        "observedAt": observed_at,
    }
    if image_url:
        data["image_url"] = image_url

    return robot_envelope(
        "trash_detected",
        robot_id,
        robot_name,
        data,
        timestamp=observed_at,
    )
