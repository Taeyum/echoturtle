#!/usr/bin/env bash
set -eo pipefail

WORKSPACE="${WORKSPACE:-/home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws}"
ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-14}"
ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"
WATCH_SECONDS="${WATCH_SECONDS:-8}"
RESET_DAEMON="true"

usage() {
  cat <<'USAGE'
Usage:
  check_laptop_nav2_goal_topics.sh [--watch SECONDS] [--no-daemon-reset]

Examples:
  check_laptop_nav2_goal_topics.sh
  check_laptop_nav2_goal_topics.sh --watch 20

While --watch is running, click "2D Goal Pose" in RViz to see whether
/goal_pose, /plan, /cmd_vel_nav, and /cmd_vel are published.
USAGE
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --watch)
      WATCH_SECONDS="${2:?missing seconds after --watch}"
      shift 2
      ;;
    --no-daemon-reset)
      RESET_DAEMON="false"
      shift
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

if [[ "${RESET_DAEMON}" == "true" ]]; then
  pgrep -af 'ros2cli.daemon' | awk '{print $1}' | xargs -r kill -9 2>/dev/null || true
  ros2 daemon stop >/dev/null 2>&1 || true
  ros2 daemon start >/dev/null 2>&1 || true
  sleep 2
fi

echo "=== env ==="
echo "ROS_DOMAIN_ID=${ROS_DOMAIN_ID}"
echo "ROS_LOCALHOST_ONLY=${ROS_LOCALHOST_ONLY}"
echo

echo "=== nodes ==="
ros2 node list | sort | grep -E 'rviz|camera|robot_state|joint_state|rtabmap|rgbd|map_server|controller_server|planner_server|bt_navigator|velocity_smoother|cmd_vel_to_motor' || true
echo

echo "=== lifecycle ==="
for node in /map_server /controller_server /planner_server /bt_navigator /velocity_smoother; do
  printf '%s ' "${node}"
  timeout 6 ros2 lifecycle get "${node}" || echo "NO_RESPONSE"
done
echo

echo "=== action/topic wiring ==="
ros2 action info /navigate_to_pose || true
echo
ros2 topic info /rtabmap/initialpose -v | grep -E 'Publisher count|Subscription count|Node name: (rviz2|rtabmap)' || true
echo
ros2 topic info /goal_pose -v | grep -E 'Publisher count|Subscription count|Node name: (rviz2|bt_navigator|rtabmap)' || true
echo
ros2 topic info /cmd_vel -v | grep -E 'Publisher count|Subscription count|Node name: (velocity_smoother|cmd_vel_to_motor|behavior_server)' || true
echo

echo "=== live probe (${WATCH_SECONDS}s) ==="
python3 - "${WATCH_SECONDS}" <<'PY'
import sys
import time

import rclpy
from action_msgs.msg import GoalStatusArray
from geometry_msgs.msg import PoseStamped, Twist
from nav_msgs.msg import Path
from rclpy.qos import HistoryPolicy, QoSProfile, ReliabilityPolicy
from rtabmap_msgs.msg import OdomInfo
from tf2_ros import Buffer, TransformListener

watch_seconds = float(sys.argv[1])
sensor_qos = QoSProfile(
    history=HistoryPolicy.KEEP_LAST,
    depth=10,
    reliability=ReliabilityPolicy.BEST_EFFORT,
)

rclpy.init()
node = rclpy.create_node("duri_nav2_goal_probe")
tf_buffer = Buffer()
tf_listener = TransformListener(tf_buffer, node)
counts = {
    "/goal_pose": 0,
    "/plan": 0,
    "/local_plan": 0,
    "/cmd_vel_nav": 0,
    "/cmd_vel": 0,
    "/rtabmap/odom_info": 0,
    "/navigate_to_pose/_action/status": 0,
}
nonzero_counts = {
    "/cmd_vel_nav": 0,
    "/cmd_vel": 0,
}

def pose_cb(msg):
    counts["/goal_pose"] += 1
    print(
        f"/goal_pose #{counts['/goal_pose']}: "
        f"frame={msg.header.frame_id} x={msg.pose.position.x:.3f} y={msg.pose.position.y:.3f}"
    )

def plan_cb(name):
    def _cb(msg):
        counts[name] += 1
        last = msg.poses[-1].pose.position if msg.poses else None
        if last:
            print(f"{name} #{counts[name]}: poses={len(msg.poses)} goal=({last.x:.3f}, {last.y:.3f})")
        else:
            print(f"{name} #{counts[name]}: empty")
    return _cb

def twist_cb(name):
    def _cb(msg):
        counts[name] += 1
        if abs(msg.linear.x) > 1e-4 or abs(msg.angular.z) > 1e-4:
            nonzero_counts[name] += 1
        print(f"{name} #{counts[name]}: lin.x={msg.linear.x:.3f} ang.z={msg.angular.z:.3f}")
    return _cb

def odom_info_cb(msg):
    counts["/rtabmap/odom_info"] += 1
    if counts["/rtabmap/odom_info"] <= 3:
        print(
            "/rtabmap/odom_info: "
            f"lost={msg.lost} matches={msg.matches} inliers={msg.inliers} features={msg.features} "
            f"local_map_size={msg.local_map_size}"
        )

def status_cb(msg):
    counts["/navigate_to_pose/_action/status"] += 1
    statuses = [str(status.status) for status in msg.status_list[-4:]]
    print(f"/navigate_to_pose/_action/status: recent_status={','.join(statuses) if statuses else 'none'}")

node.create_subscription(PoseStamped, "/goal_pose", pose_cb, 10)
node.create_subscription(Path, "/plan", plan_cb("/plan"), 10)
node.create_subscription(Path, "/local_plan", plan_cb("/local_plan"), 10)
node.create_subscription(Twist, "/cmd_vel_nav", twist_cb("/cmd_vel_nav"), 10)
node.create_subscription(Twist, "/cmd_vel", twist_cb("/cmd_vel"), 10)
node.create_subscription(OdomInfo, "/rtabmap/odom_info", odom_info_cb, sensor_qos)
node.create_subscription(GoalStatusArray, "/navigate_to_pose/_action/status", status_cb, 10)

end_time = time.time() + watch_seconds
tf_printed = False
while time.time() < end_time:
    rclpy.spin_once(node, timeout_sec=0.2)
    if not tf_printed:
        try:
            tf = tf_buffer.lookup_transform("map", "base_footprint", rclpy.time.Time())
            trans = tf.transform.translation
            rot = tf.transform.rotation
            print(
                "tf map->base_footprint: "
                f"x={trans.x:.3f} y={trans.y:.3f} z={trans.z:.3f} "
                f"qz={rot.z:.3f} qw={rot.w:.3f}"
            )
            tf_printed = True
        except Exception:
            pass

print("=== received counts ===")
for name, count in counts.items():
    print(f"{name}: {count}")
print("=== nonzero command counts ===")
for name, count in nonzero_counts.items():
    print(f"{name}: {count}")
if counts["/goal_pose"] > 0 and counts["/plan"] > 0 and counts["/cmd_vel_nav"] == 0:
    print("[DIAG] Goal and global plan arrived, but controller did not publish /cmd_vel_nav.")
elif counts["/cmd_vel_nav"] > 0 and counts["/cmd_vel"] == 0:
    print("[DIAG] Controller published /cmd_vel_nav, but velocity_smoother did not publish /cmd_vel.")
elif nonzero_counts["/cmd_vel"] > 0:
    print("[DIAG] Nav2 command path is alive up to /cmd_vel.")
elif counts["/cmd_vel"] > 0:
    print("[DIAG] /cmd_vel is publishing only zero commands during this watch window.")
else:
    print("[DIAG] No command observed during this watch window.")

node.destroy_node()
rclpy.shutdown()
PY
