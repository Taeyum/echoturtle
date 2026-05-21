#!/usr/bin/env python3
"""
다중 프레임 탐지 융합 ROS2 노드 (Phase 6)

구독 토픽:
  /detected_objects_map            (vision_msgs/Detection3DArray, frame: map)

발행 토픽:
  /confirmed_trash                 (vision_msgs/Detection3DArray, frame: map)

매 프레임 독립으로 들어오는 탐지를 시공간적으로 병합하여 중복을 제거하고
같은 위치 + 같은 클래스가 N회 누적되면 CONFIRMED로 승격하여 trash_id를 부여합니다.

알고리즘 (phase5_to_9_decisions.md §8 결정사항):
  - 거리 임계값: 0.5m (같은 객체로 간주)
  - 클래스 매칭: 같은 trash_type만 병합
  - 위치 갱신: 최신값 사용 (평균은 drift 유발)
  - CONFIRMED 임계 N: 3회
  - CONFIRMED 이후 같은 위치 탐지는 새 후보 등록 차단 (Q 중복 방지)

trash_id 형식 (§2):
  trash_{YYYYMMDD}_{robot_short}_{NNNNNN}
  예: trash_20260513_duri_000001

trash_type 매핑 (§3):
  YOLO 영문 소문자 → API 대문자 코드 (CIGARETTE_BUTT, PLASTIC_BOTTLE 등)

서브태스크:
  S14P31C205-721: 공간 기반 클러스터링
  S14P31C205-722: 프레임 간 객체 ID 추적 및 매칭
  S14P31C205-723: Confidence 누적 + 통합 검증

실행:
  ros2 run trashbot_perception trash_aggregator
  ros2 run trashbot_perception trash_aggregator --ros-args -p robot_short:=mari
"""

import math
import sys
from dataclasses import dataclass, field
from datetime import datetime
from enum import Enum
from typing import Dict, List, Optional

import rclpy
from rclpy.node import Node
from vision_msgs.msg import Detection3D, Detection3DArray, ObjectHypothesisWithPose

INPUT_TOPIC = "/detected_objects_map"
OUTPUT_TOPIC = "/confirmed_trash"

DEFAULT_ROBOT_SHORT = "duri"
DEFAULT_DISTANCE_THRESHOLD_M = 0.5
DEFAULT_CONFIRM_THRESHOLD_N = 3

# §3 — YOLO 영문 소문자 → API 대문자 코드
# Current fine-tuned 9-class model labels are kept explicit here so
# /confirmed_trash does not collapse useful detections into UNKNOWN_TRASH.
YOLO_TO_API_TRASH_TYPE: Dict[str, str] = {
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
UNKNOWN_TRASH_TYPE = "UNKNOWN_TRASH"


class TrackState(str, Enum):
    CANDIDATE = "CANDIDATE"
    CONFIRMED = "CONFIRMED"


@dataclass
class TrackedDetection:
    """클러스터링 + 상태 머신의 단위. 같은 trash_id 후보를 누적."""
    trash_type: str                   # API 대문자 코드 (PLASTIC_BOTTLE 등)
    x: float
    y: float
    z: float
    hit_count: int = 1
    state: TrackState = TrackState.CANDIDATE
    trash_id: Optional[str] = None    # CONFIRMED 시점에 발급
    last_score: float = 0.0
    raw_detection: Optional[Detection3D] = None  # 마지막 원본 (재발행용)

    def distance_to(self, x: float, y: float, z: float) -> float:
        return math.sqrt(
            (self.x - x) ** 2 + (self.y - y) ** 2 + (self.z - z) ** 2
        )


class TrashIDAllocator:
    """§2 — trash_{YYYYMMDD}_{robot_short}_{NNNNNN} 로컬 발급."""

    def __init__(self, robot_short: str) -> None:
        self.robot_short = robot_short
        self.counter = 0

    def next(self) -> str:
        self.counter += 1
        # KST 가정 (Jetson 시스템 시각). 추후 timezone 명시 필요시 보강.
        date_str = datetime.now().strftime("%Y%m%d")
        return f"trash_{date_str}_{self.robot_short}_{self.counter:06d}"


class TrashAggregator(Node):
    def __init__(self) -> None:
        super().__init__("trash_aggregator")

        self.declare_parameter("robot_short", DEFAULT_ROBOT_SHORT)
        self.declare_parameter("distance_threshold_m", DEFAULT_DISTANCE_THRESHOLD_M)
        self.declare_parameter("confirm_threshold_n", DEFAULT_CONFIRM_THRESHOLD_N)

        self.robot_short: str = (
            self.get_parameter("robot_short").get_parameter_value().string_value
        )
        self.distance_threshold: float = (
            self.get_parameter("distance_threshold_m").get_parameter_value().double_value
        )
        self.confirm_threshold: int = (
            self.get_parameter("confirm_threshold_n").get_parameter_value().integer_value
        )

        self.id_allocator = TrashIDAllocator(self.robot_short)
        self.tracks: List[TrackedDetection] = []

        self.sub = self.create_subscription(
            Detection3DArray, INPUT_TOPIC, self._on_detection, 10
        )
        self.pub = self.create_publisher(Detection3DArray, OUTPUT_TOPIC, 10)

        self.get_logger().info(
            f"trash_aggregator 시작: {INPUT_TOPIC} → {OUTPUT_TOPIC}  "
            f"(robot_short={self.robot_short}, "
            f"dist_threshold={self.distance_threshold}m, "
            f"confirm_N={self.confirm_threshold})"
        )

    # --- 알고리즘 진입점 -------------------------------------------------

    def _on_detection(self, msg: Detection3DArray) -> None:
        if not msg.detections:
            return

        confirmed_this_frame: List[TrackedDetection] = []

        for det in msg.detections:
            trash_type = self._resolve_trash_type(det)
            position = det.bbox.center.position
            score = self._best_score(det)

            track = self._find_matching_track(
                trash_type, position.x, position.y, position.z
            )

            if track is None:
                # 새 CANDIDATE 등록
                new_track = TrackedDetection(
                    trash_type=trash_type,
                    x=position.x,
                    y=position.y,
                    z=position.z,
                    last_score=score,
                    raw_detection=det,
                )
                self.tracks.append(new_track)
                self.get_logger().debug(
                    f"[NEW CANDIDATE] {trash_type} @ "
                    f"({position.x:.2f}, {position.y:.2f}, {position.z:.2f})"
                )
                continue

            # 기존 track 매칭 — 위치 갱신(최신값) + hit++
            track.x = position.x
            track.y = position.y
            track.z = position.z
            track.last_score = score
            track.raw_detection = det

            # CONFIRMED 이상 상태는 hit만 누적 (재발행 X, 새 후보 차단)
            if track.state == TrackState.CONFIRMED:
                self.get_logger().debug(
                    f"[CONFIRMED HIT] {track.trash_id} (재발행 안 함)"
                )
                continue

            track.hit_count += 1
            self.get_logger().debug(
                f"[CANDIDATE {track.hit_count}/{self.confirm_threshold}] "
                f"{trash_type} @ ({track.x:.2f}, {track.y:.2f}, {track.z:.2f})"
            )

            if track.hit_count >= self.confirm_threshold:
                track.state = TrackState.CONFIRMED
                track.trash_id = self.id_allocator.next()
                confirmed_this_frame.append(track)
                self.get_logger().info(
                    f"[CONFIRMED] {track.trash_id} ({track.trash_type}) @ "
                    f"({track.x:.2f}, {track.y:.2f}, {track.z:.2f})"
                )

        if confirmed_this_frame:
            self._publish_confirmed(msg.header, confirmed_this_frame)

    # --- 보조 로직 -------------------------------------------------------

    def _resolve_trash_type(self, det: Detection3D) -> str:
        """첫 hypothesis의 class_id(YOLO 영문 라벨)를 API 코드로 매핑."""
        if not det.results:
            return UNKNOWN_TRASH_TYPE
        yolo_label = det.results[0].hypothesis.class_id.lower()
        return YOLO_TO_API_TRASH_TYPE.get(yolo_label, UNKNOWN_TRASH_TYPE)

    def _best_score(self, det: Detection3D) -> float:
        if not det.results:
            return 0.0
        return float(det.results[0].hypothesis.score)

    def _find_matching_track(
        self, trash_type: str, x: float, y: float, z: float
    ) -> Optional[TrackedDetection]:
        """같은 trash_type + distance_threshold 이내에서 가장 가까운 track."""
        best: Optional[TrackedDetection] = None
        best_dist = self.distance_threshold
        for track in self.tracks:
            if track.trash_type != trash_type:
                continue
            d = track.distance_to(x, y, z)
            if d <= best_dist:
                best = track
                best_dist = d
        return best

    def _publish_confirmed(
        self,
        in_header,
        confirmed: List[TrackedDetection],
    ) -> None:
        """CONFIRMED 도달 시점에 1회 발행. trash_id는 hypothesis.class_id에 임시 저장.

        TODO: 출력 메시지 형식은 §10.1 / Phase 7 확정 후 재검토.
              현재는 Detection3DArray 재사용 + class_id를 'PLASTIC_BOTTLE:trash_...'
              포맷으로 박는 방안. 커스텀 메시지로 갈지 EM 협의 필요.
        """
        out = Detection3DArray()
        out.header = in_header  # frame_id=map, stamp 그대로

        for track in confirmed:
            det = Detection3D()
            det.header = in_header
            det.bbox.center.position.x = track.x
            det.bbox.center.position.y = track.y
            det.bbox.center.position.z = track.z
            det.bbox.center.orientation.w = 1.0

            hyp = ObjectHypothesisWithPose()
            hyp.hypothesis.class_id = f"{track.trash_type}:{track.trash_id}"
            hyp.hypothesis.score = track.last_score
            det.results.append(hyp)

            out.detections.append(det)

        self.pub.publish(out)


def main() -> int:
    rclpy.init()
    try:
        node = TrashAggregator()
    except Exception as e:
        print(f"[trash_aggregator] 시작 실패: {e}", file=sys.stderr)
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
