#!/usr/bin/env bash
set -eo pipefail

WORKSPACE="${WORKSPACE:-/home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws}"
ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-14}"
ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"
FORWARD_M="${FORWARD_M:-0.10}"
SIDE_M="${SIDE_M:-0.0}"
YAW_DEG="${YAW_DEG:-0.0}"
PUBLISH_COUNT="${PUBLISH_COUNT:-1}"

usage() {
  cat <<'USAGE'
Usage:
  send_laptop_nav2_relative_goal.sh [--forward M] [--side M] [--yaw-deg DEG]

Publishes /goal_pose in the same path RViz uses.
The target is computed from the current map->base_footprint TF.

Examples:
  send_laptop_nav2_relative_goal.sh --forward 0.10
  send_laptop_nav2_relative_goal.sh --forward 0.0 --yaw-deg 25
USAGE
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --forward)
      FORWARD_M="${2:?missing meters after --forward}"
      shift 2
      ;;
    --side)
      SIDE_M="${2:?missing meters after --side}"
      shift 2
      ;;
    --yaw-deg)
      YAW_DEG="${2:?missing degrees after --yaw-deg}"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "[ERROR] unknown argument: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
done

cd "${WORKSPACE}"
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID
export ROS_LOCALHOST_ONLY

python3 - "${FORWARD_M}" "${SIDE_M}" "${YAW_DEG}" "${PUBLISH_COUNT}" <<'PY'
import math
import sys
import time

import rclpy
from geometry_msgs.msg import PoseStamped
from tf2_ros import Buffer, TransformListener

forward = float(sys.argv[1])
side = float(sys.argv[2])
yaw_delta = math.radians(float(sys.argv[3]))
publish_count = int(sys.argv[4])

try:
    sys.stdout.reconfigure(line_buffering=True)
except Exception:
    pass


def yaw_from_quat(q):
    siny_cosp = 2.0 * (q.w * q.z + q.x * q.y)
    cosy_cosp = 1.0 - 2.0 * (q.y * q.y + q.z * q.z)
    return math.atan2(siny_cosp, cosy_cosp)


def quat_from_yaw(yaw):
    msg = PoseStamped().pose.orientation
    msg.z = math.sin(yaw / 2.0)
    msg.w = math.cos(yaw / 2.0)
    return msg


rclpy.init()
node = rclpy.create_node("duri_relative_goal_sender")
tf_buffer = Buffer()
tf_listener = TransformListener(tf_buffer, node)
pub = node.create_publisher(PoseStamped, "/goal_pose", 10)

deadline = time.time() + 5.0
tf = None
while time.time() < deadline:
    rclpy.spin_once(node, timeout_sec=0.1)
    try:
        tf = tf_buffer.lookup_transform("map", "base_footprint", rclpy.time.Time())
        break
    except Exception:
        pass

if tf is None:
    raise SystemExit("[ERROR] map->base_footprint TF is not available")

t = tf.transform.translation
current_yaw = yaw_from_quat(tf.transform.rotation)
target_x = t.x + math.cos(current_yaw) * forward - math.sin(current_yaw) * side
target_y = t.y + math.sin(current_yaw) * forward + math.cos(current_yaw) * side
target_yaw = current_yaw + yaw_delta

goal = PoseStamped()
goal.header.frame_id = "map"
goal.pose.position.x = target_x
goal.pose.position.y = target_y
goal.pose.position.z = 0.0
goal.pose.orientation = quat_from_yaw(target_yaw)

print(
    "publish /goal_pose: "
    f"current=({t.x:.3f},{t.y:.3f},{math.degrees(current_yaw):.1f}deg) "
    f"offset=(forward={forward:.3f}, side={side:.3f}, yaw_delta={math.degrees(yaw_delta):.1f}deg) "
    f"target=({target_x:.3f},{target_y:.3f},{math.degrees(target_yaw):.1f}deg)"
)

deadline = time.time() + 3.0
while pub.get_subscription_count() == 0 and time.time() < deadline:
    rclpy.spin_once(node, timeout_sec=0.1)

if pub.get_subscription_count() == 0:
    print("[WARN] /goal_pose has no visible subscriber yet; publishing anyway")

time.sleep(0.2)
for _ in range(publish_count):
    goal.header.stamp = node.get_clock().now().to_msg()
    pub.publish(goal)
    rclpy.spin_once(node, timeout_sec=0.05)
    time.sleep(0.15)

node.destroy_node()
rclpy.shutdown()
PY
