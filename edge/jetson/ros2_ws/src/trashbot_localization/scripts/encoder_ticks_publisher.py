#!/usr/bin/env python3
"""Publish raw cumulative motor encoder ticks to /motor/encoder_ticks."""

import argparse
from pathlib import Path
import sys

import rclpy
from rclpy.node import Node
from std_msgs.msg import Int64MultiArray


def add_edge_to_pythonpath():
    """Make repo-local jetson.libs imports work from ROS package scripts."""
    candidates = []
    path = Path(__file__).resolve()

    for parent in (path.parent, *path.parents):
        if parent.name == "edge" and (parent / "jetson").is_dir():
            candidates.append(parent)
        edge_dir = parent / "edge"
        if (edge_dir / "jetson" / "libs").is_dir():
            candidates.append(edge_dir)

    for fixed in (
        Path("/home/jetson/S14P31C205/edge"),
        Path("/home/ssafy/my_ws/git_lab/S14P31C205/edge"),
    ):
        candidates.append(fixed)

    for candidate in candidates:
        if (candidate / "jetson" / "libs").is_dir():
            candidate_str = str(candidate)
            if candidate_str not in sys.path:
                sys.path.insert(0, candidate_str)
            return


add_edge_to_pythonpath()

from jetson.libs.control.drivers.encoder import DualMotorEncoderDriver  # noqa: E402


class EncoderTicksPublisher(Node):
    def __init__(self, *, default_poll=False, default_rate_hz=50.0):
        super().__init__("encoder_ticks_publisher")

        self.output_topic = self.declare_parameter(
            "output_topic", "/motor/encoder_ticks"
        ).value
        self.rate_hz = float(self.declare_parameter("rate_hz", default_rate_hz).value)
        self.poll = bool(self.declare_parameter("poll", default_poll).value)
        self.reset_on_start = bool(
            self.declare_parameter("reset_on_start", False).value
        )

        if self.rate_hz <= 0.0:
            raise ValueError("rate_hz must be positive")

        self.driver = DualMotorEncoderDriver()
        self.driver.setup()
        if self.reset_on_start:
            self.driver.reset()

        self.publisher = self.create_publisher(Int64MultiArray, self.output_topic, 10)
        self.timer = self.create_timer(1.0 / self.rate_hz, self.on_timer)

        self.get_logger().info(
            f"Publishing encoder ticks to {self.output_topic} "
            f"at {self.rate_hz:.1f} Hz (poll={self.poll}, "
            f"reset_on_start={self.reset_on_start})"
        )

    def on_timer(self):
        if self.poll:
            self.driver.poll()

        left_count, right_count = self.driver.get_counts()
        msg = Int64MultiArray()
        msg.data = [int(left_count), int(right_count)]
        self.publisher.publish(msg)

    def destroy_node(self):
        try:
            self.driver.cleanup()
        finally:
            super().destroy_node()


def parse_legacy_args(argv):
    parser = argparse.ArgumentParser(add_help=False)
    parser.add_argument("--poll", action="store_true")
    parser.add_argument("--rate", type=float, default=None)
    parsed, remaining = parser.parse_known_args(argv)
    return parsed, remaining


def main(args=None):
    argv = sys.argv[1:] if args is None else args
    legacy_args, ros_args = parse_legacy_args(argv)

    rclpy.init(args=[sys.argv[0], *ros_args])
    node = None
    try:
        node = EncoderTicksPublisher(
            default_poll=legacy_args.poll,
            default_rate_hz=legacy_args.rate or 50.0,
        )
        rclpy.spin(node)
    finally:
        if node is not None:
            node.destroy_node()
        if rclpy.ok():
            rclpy.shutdown()


if __name__ == "__main__":
    main()
