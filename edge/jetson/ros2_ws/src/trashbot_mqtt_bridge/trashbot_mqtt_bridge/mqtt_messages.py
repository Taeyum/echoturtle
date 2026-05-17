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
) -> Dict[str, Any]:
    """Build a robot-originated MQTT envelope."""

    return {
        "message_id": new_message_id(),
        "type": message_type,
        "robot_id": robot_id,
        "robot_name": robot_name,
        "timestamp": now_iso(),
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
) -> Dict[str, Any]:
    return robot_envelope(
        "trash_detected",
        robot_id,
        robot_name,
        {
            "trash_id": trash_id,
            "plogging_id": plogging_id,
            "trash_type": trash_type,
            "cleaning_method": cleaning_method_for(trash_type),
            "confidence": confidence,
            "position": position,
        },
    )
