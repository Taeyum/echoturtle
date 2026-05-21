#!/usr/bin/env python3
"""Bridge /cmd_vel Twist commands to the MDD10A motor controller."""

from pathlib import Path
import sys

import rclpy
from geometry_msgs.msg import Twist
from rclpy.node import Node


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

from jetson.libs.control.drivers.mdd10a import MDD10AController  # noqa: E402


def clamp(value, lower, upper):
    return max(lower, min(upper, value))


def apply_deadband(value, deadband):
    return 0.0 if abs(value) < deadband else value


class CmdVelToMotor(Node):
    def __init__(self):
        super().__init__("cmd_vel_to_motor")

        self.cmd_vel_topic = self.declare_parameter("cmd_vel_topic", "/cmd_vel").value
        self.max_motor_speed = float(
            self.declare_parameter("max_motor_speed", 0.15).value
        )
        self.min_motor_speed = float(
            self.declare_parameter("min_motor_speed", 0.0).value
        )
        self.max_linear_speed_mps = float(
            self.declare_parameter("max_linear_speed_mps", 0.3).value
        )
        self.max_angular_speed_radps = float(
            self.declare_parameter("max_angular_speed_radps", 1.0).value
        )
        self.cmd_timeout_s = float(
            self.declare_parameter("cmd_timeout_s", 0.4).value
        )
        self.deadband = float(self.declare_parameter("deadband", 0.02).value)
        self.left_motor_scale = float(
            self.declare_parameter("left_motor_scale", 1.0).value
        )
        self.right_motor_scale = float(
            self.declare_parameter("right_motor_scale", 1.0).value
        )
        self.timer_period_s = float(
            self.declare_parameter("timer_period_s", 0.05).value
        )
        self.left_motor_scale = float(
            self.declare_parameter("left_motor_scale", 1.0).value
        )
        self.right_motor_scale = float(
            self.declare_parameter("right_motor_scale", 1.0).value
        )

        if not 0.0 < self.max_motor_speed <= 1.0:
            raise ValueError("max_motor_speed must be in (0.0, 1.0]")
        if not 0.0 <= self.min_motor_speed <= self.max_motor_speed:
            raise ValueError("min_motor_speed must be in [0.0, max_motor_speed]")
        if self.max_linear_speed_mps <= 0.0:
            raise ValueError("max_linear_speed_mps must be positive")
        if self.max_angular_speed_radps <= 0.0:
            raise ValueError("max_angular_speed_radps must be positive")
        if self.cmd_timeout_s <= 0.0:
            raise ValueError("cmd_timeout_s must be positive")
        if self.deadband < 0.0:
            raise ValueError("deadband must be >= 0.0")
        if self.left_motor_scale <= 0.0:
            raise ValueError("left_motor_scale must be positive")
        if self.right_motor_scale <= 0.0:
            raise ValueError("right_motor_scale must be positive")
        if self.timer_period_s <= 0.0:
            raise ValueError("timer_period_s must be positive")
        if not 0.0 < self.left_motor_scale <= 1.5:
            raise ValueError("left_motor_scale must be in (0.0, 1.5]")
        if not 0.0 < self.right_motor_scale <= 1.5:
            raise ValueError("right_motor_scale must be in (0.0, 1.5]")

        self.motor = MDD10AController()
        self.motor.setup()
        self.last_cmd_time = None
        self.is_stopped = True

        self.subscription = self.create_subscription(
            Twist,
            self.cmd_vel_topic,
            self.on_cmd_vel,
            10,
        )
        self.timer = self.create_timer(self.timer_period_s, self.on_timer)

        self.get_logger().info(
            "Bridging Twist to MDD10A "
            f"{self.cmd_vel_topic} -> motors "
            f"(max_motor_speed={self.max_motor_speed:.2f}, "
            f"min_motor_speed={self.min_motor_speed:.2f}, "
            f"max_linear={self.max_linear_speed_mps:.2f} m/s, "
            f"max_angular={self.max_angular_speed_radps:.2f} rad/s, "
            f"timeout={self.cmd_timeout_s:.2f}s, deadband={self.deadband:.3f}, "
            f"left_scale={self.left_motor_scale:.3f}, "
            f"right_scale={self.right_motor_scale:.3f})"
        )

    def on_cmd_vel(self, msg):
        linear_norm = msg.linear.x / self.max_linear_speed_mps
        angular_norm = msg.angular.z / self.max_angular_speed_radps

        left = self.motor_speed_from_normalized(
            apply_deadband(linear_norm - angular_norm, self.deadband)
        )
        right = self.motor_speed_from_normalized(
            apply_deadband(linear_norm + angular_norm, self.deadband)
        )
        left = self.apply_motor_scale(left, self.left_motor_scale)
        right = self.apply_motor_scale(right, self.right_motor_scale)

        self.motor.set_motor_speeds(left, right)
        self.last_cmd_time = self.get_clock().now()
        self.is_stopped = left == 0.0 and right == 0.0

    def apply_motor_scale(self, speed, scale):
        return clamp(speed * scale, -1.0, 1.0)

    def motor_speed_from_normalized(self, value):
        clamped = clamp(value, -1.0, 1.0)
        magnitude = abs(clamped)
        if magnitude == 0.0:
            return 0.0

        speed_range = self.max_motor_speed - self.min_motor_speed
        speed = self.min_motor_speed + speed_range * magnitude
        return speed if clamped > 0.0 else -speed

    def on_timer(self):
        if self.last_cmd_time is None:
            return
        elapsed_s = (self.get_clock().now() - self.last_cmd_time).nanoseconds * 1e-9
        if elapsed_s > self.cmd_timeout_s and not self.is_stopped:
            self.get_logger().warn(
                f"No {self.cmd_vel_topic} for {elapsed_s:.2f}s; stopping motors"
            )
            self.stop_motors()

    def stop_motors(self):
        try:
            self.motor.stop()
        finally:
            self.is_stopped = True

    def destroy_node(self):
        try:
            self.stop_motors()
            self.motor.cleanup()
        finally:
            super().destroy_node()


def main(args=None):
    rclpy.init(args=args)
    node = None
    try:
        node = CmdVelToMotor()
        rclpy.spin(node)
    finally:
        if node is not None:
            node.destroy_node()
        if rclpy.ok():
            rclpy.shutdown()


if __name__ == "__main__":
    main()
