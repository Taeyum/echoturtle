#!/usr/bin/env bash
set -eo pipefail

WORKSPACE="${WORKSPACE:-/home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws}"
ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-14}"
ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"
CMD_TOPIC="${CMD_TOPIC:-/cmd_vel}"
LINEAR_X="${LINEAR_X:-0.0}"
ANGULAR_Z="${ANGULAR_Z:-0.35}"
DURATION_S="${DURATION_S:-2.0}"
RATE_HZ="${RATE_HZ:-20.0}"

usage() {
  cat <<'USAGE'
Usage:
  probe_laptop_cmd_motion_response.sh [--linear X] [--angular Z] [--seconds S] [--topic TOPIC]

Publish a short Twist command and measure map->base_footprint motion.
Run this only when the robot has clear space.

Examples:
  probe_laptop_cmd_motion_response.sh --linear 0.10 --angular 0.0 --seconds 2
  probe_laptop_cmd_motion_response.sh --linear 0.0 --angular 0.35 --seconds 2
USAGE
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --linear)
      LINEAR_X="${2:?missing value after --linear}"
      shift 2
      ;;
    --angular)
      ANGULAR_Z="${2:?missing value after --angular}"
      shift 2
      ;;
    --seconds)
      DURATION_S="${2:?missing value after --seconds}"
      shift 2
      ;;
    --topic)
      CMD_TOPIC="${2:?missing value after --topic}"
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

python3 - "${CMD_TOPIC}" "${LINEAR_X}" "${ANGULAR_Z}" "${DURATION_S}" "${RATE_HZ}" <<'PY'
import math
import sys
import time

import rclpy
from geometry_msgs.msg import Twist
from rclpy.duration import Duration
from tf2_ros import Buffer, TransformListener

topic = sys.argv[1]
linear_x = float(sys.argv[2])
angular_z = float(sys.argv[3])
duration_s = float(sys.argv[4])
rate_hz = float(sys.argv[5])

try:
    sys.stdout.reconfigure(line_buffering=True)
except Exception:
    pass


def yaw_from_quat(q):
    siny_cosp = 2.0 * (q.w * q.z + q.x * q.y)
    cosy_cosp = 1.0 - 2.0 * (q.y * q.y + q.z * q.z)
    return math.atan2(siny_cosp, cosy_cosp)


def angle_diff(a, b):
    return math.atan2(math.sin(a - b), math.cos(a - b))


def lookup_pose(tf_buffer, target="map", source="base_footprint", timeout_s=5.0):
    deadline = time.time() + timeout_s
    last_exc = None
    while time.time() < deadline:
        try:
            tf = tf_buffer.lookup_transform(
                target,
                source,
                rclpy.time.Time(),
                timeout=Duration(seconds=0.1),
            )
            t = tf.transform.translation
            q = tf.transform.rotation
            return t.x, t.y, yaw_from_quat(q)
        except Exception as exc:
            last_exc = exc
            rclpy.spin_once(node, timeout_sec=0.05)
    raise RuntimeError(f"{target}->{source} TF unavailable: {last_exc}")


rclpy.init()
node = rclpy.create_node("duri_cmd_motion_response_probe")
tf_buffer = Buffer(cache_time=Duration(seconds=10.0))
tf_listener = TransformListener(tf_buffer, node)
pub = node.create_publisher(Twist, topic, 10)

start = lookup_pose(tf_buffer)
print(
    "start map->base_footprint: "
    f"x={start[0]:.3f} y={start[1]:.3f} yaw={math.degrees(start[2]):.1f}deg"
)
print(
    "publishing command: "
    f"topic={topic} linear.x={linear_x:.3f} angular.z={angular_z:.3f} "
    f"duration={duration_s:.2f}s"
)

cmd = Twist()
cmd.linear.x = linear_x
cmd.angular.z = angular_z
stop = Twist()

period = 1.0 / rate_hz
deadline = time.time() + duration_s
samples = 0
while time.time() < deadline:
    pub.publish(cmd)
    samples += 1
    rclpy.spin_once(node, timeout_sec=0.0)
    time.sleep(period)

for _ in range(8):
    pub.publish(stop)
    rclpy.spin_once(node, timeout_sec=0.02)
    time.sleep(0.05)

time.sleep(0.5)
end = lookup_pose(tf_buffer)
dx = end[0] - start[0]
dy = end[1] - start[1]
dist = math.hypot(dx, dy)
dyaw = angle_diff(end[2], start[2])
print(
    "end map->base_footprint: "
    f"x={end[0]:.3f} y={end[1]:.3f} yaw={math.degrees(end[2]):.1f}deg"
)
print(
    "delta: "
    f"dx={dx:.3f} dy={dy:.3f} dist={dist:.3f}m "
    f"dyaw={math.degrees(dyaw):.1f}deg samples={samples}"
)

if abs(linear_x) > 1e-4 and dist < 0.03:
    print("[DIAG] Linear command was sent, but map pose barely moved.")
if abs(angular_z) > 1e-4 and abs(math.degrees(dyaw)) < 5.0:
    print("[DIAG] Angular command was sent, but map yaw barely changed.")

node.destroy_node()
rclpy.shutdown()
PY
