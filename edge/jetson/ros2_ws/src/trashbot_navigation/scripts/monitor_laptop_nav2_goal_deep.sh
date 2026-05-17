#!/usr/bin/env bash
set -eo pipefail

WORKSPACE="${WORKSPACE:-/home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws}"
ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-14}"
ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"
WATCH_SECONDS="${WATCH_SECONDS:-30}"
VERBOSE="0"

usage() {
  cat <<'USAGE'
Usage:
  monitor_laptop_nav2_goal_deep.sh [--watch SECONDS] [--verbose]

Run this on the laptop while the robot stack is already running.
Click "2D Goal Pose" in RViz during the watch window.

It monitors:
  - RViz goal input: /goal_pose
  - Nav2 planner/controller action status
  - global/local plans
  - /cmd_vel_nav and /cmd_vel
  - RTAB-Map odometry health
  - map/base and odom/base TF
  - local/global costmap cost at base_footprint
  - lifecycle service responses
USAGE
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --watch)
      WATCH_SECONDS="${2:?missing seconds after --watch}"
      shift 2
      ;;
    --verbose)
      VERBOSE="1"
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

python3 - "${WATCH_SECONDS}" "${VERBOSE}" <<'PY'
import math
import sys
import time

import rclpy
from action_msgs.msg import GoalStatusArray
from geometry_msgs.msg import PoseStamped, Twist
from lifecycle_msgs.srv import GetState
from nav_msgs.msg import OccupancyGrid, Path
from rclpy.duration import Duration
from rclpy.qos import DurabilityPolicy, HistoryPolicy, QoSProfile, ReliabilityPolicy
from rtabmap_msgs.msg import OdomInfo
from tf2_ros import Buffer, TransformListener

watch_seconds = float(sys.argv[1])
verbose = bool(int(sys.argv[2]))
try:
    sys.stdout.reconfigure(line_buffering=True)
except Exception:
    pass

STATUS_NAMES = {
    0: "UNKNOWN",
    1: "ACCEPTED",
    2: "EXECUTING",
    3: "CANCELING",
    4: "SUCCEEDED",
    5: "CANCELED",
    6: "ABORTED",
}

sensor_qos = QoSProfile(
    history=HistoryPolicy.KEEP_LAST,
    depth=10,
    reliability=ReliabilityPolicy.BEST_EFFORT,
)

map_qos = QoSProfile(
    history=HistoryPolicy.KEEP_LAST,
    depth=1,
    reliability=ReliabilityPolicy.RELIABLE,
    durability=DurabilityPolicy.TRANSIENT_LOCAL,
)

rclpy.init()
node = rclpy.create_node("duri_nav2_goal_deep_monitor")
tf_buffer = Buffer(cache_time=Duration(seconds=10.0))
tf_listener = TransformListener(tf_buffer, node)

counts = {
    "/goal_pose": 0,
    "/plan": 0,
    "/local_plan": 0,
    "/cmd_vel_nav": 0,
    "/cmd_vel": 0,
    "/rtabmap/odom_info": 0,
    "/navigate_to_pose/_action/status": 0,
    "/compute_path_to_pose/_action/status": 0,
    "/follow_path/_action/status": 0,
    "/local_costmap/costmap": 0,
    "/global_costmap/costmap": 0,
}
nonzero_twists = {"/cmd_vel_nav": 0, "/cmd_vel": 0}
last_statuses = {}
last_status_texts = {}
last_tf = {}
last_map_tf_numeric = None
first_nonzero_cmd_tf = None
last_cost = {}
last_odom_health = None


def yaw_from_quat(q):
    siny_cosp = 2.0 * (q.w * q.z + q.x * q.y)
    cosy_cosp = 1.0 - 2.0 * (q.y * q.y + q.z * q.z)
    return math.atan2(siny_cosp, cosy_cosp)


def status_text(values):
    return ",".join(f"{v}:{STATUS_NAMES.get(v, '?')}" for v in values) if values else "none"


def print_status_line(topic, msg):
    counts[topic] += 1
    values = [status.status for status in msg.status_list[-5:]]
    last_statuses[topic] = values
    text = status_text(values)
    if verbose or last_status_texts.get(topic) != text:
        print(f"{topic}: {text}")
    last_status_texts[topic] = text


def lookup_map_base_pose():
    tf = tf_buffer.lookup_transform(
        "map",
        "base_footprint",
        rclpy.time.Time(),
        timeout=Duration(seconds=0.05),
    )
    t = tf.transform.translation
    q = tf.transform.rotation
    return t.x, t.y, yaw_from_quat(q)


def angle_diff(a, b):
    return math.atan2(math.sin(a - b), math.cos(a - b))


def pose_cb(msg):
    counts["/goal_pose"] += 1
    print(
        f"/goal_pose #{counts['/goal_pose']}: "
        f"frame={msg.header.frame_id} "
        f"x={msg.pose.position.x:.3f} y={msg.pose.position.y:.3f} "
        f"yaw={math.degrees(yaw_from_quat(msg.pose.orientation)):.1f}deg"
    )


def plan_cb(topic):
    def _cb(msg):
        counts[topic] += 1
        should_print = verbose or counts[topic] <= 5 or counts[topic] % 20 == 0
        if not should_print:
            return
        if msg.poses:
            first = msg.poses[0].pose.position
            last = msg.poses[-1].pose.position
            print(
                f"{topic} #{counts[topic]}: poses={len(msg.poses)} "
                f"start=({first.x:.3f},{first.y:.3f}) goal=({last.x:.3f},{last.y:.3f})"
            )
        else:
            print(f"{topic} #{counts[topic]}: empty")
    return _cb


def twist_cb(topic):
    def _cb(msg):
        global first_nonzero_cmd_tf
        counts[topic] += 1
        if abs(msg.linear.x) > 1e-4 or abs(msg.angular.z) > 1e-4:
            nonzero_twists[topic] += 1
            if topic == "/cmd_vel" and first_nonzero_cmd_tf is None:
                try:
                    first_nonzero_cmd_tf = lookup_map_base_pose()
                except Exception:
                    first_nonzero_cmd_tf = last_map_tf_numeric
        should_print = verbose or counts[topic] <= 5 or counts[topic] % 20 == 0
        if should_print:
            print(
                f"{topic} #{counts[topic]}: "
                f"lin.x={msg.linear.x:.3f} ang.z={msg.angular.z:.3f}"
            )
    return _cb


def odom_info_cb(msg):
    global last_odom_health
    counts["/rtabmap/odom_info"] += 1
    last_odom_health = msg
    if counts["/rtabmap/odom_info"] <= 5 or msg.lost:
        print(
            "/rtabmap/odom_info: "
            f"lost={msg.lost} matches={msg.matches} inliers={msg.inliers} "
            f"features={msg.features} local_map_size={msg.local_map_size}"
        )


def cost_at_base(msg):
    try:
        tf = tf_buffer.lookup_transform(
            msg.header.frame_id,
            "base_footprint",
            rclpy.time.Time(),
            timeout=Duration(seconds=0.05),
        )
        x = tf.transform.translation.x
        y = tf.transform.translation.y
    except Exception as exc:
        return f"TF_FAIL({type(exc).__name__})"

    ox = msg.info.origin.position.x
    oy = msg.info.origin.position.y
    res = msg.info.resolution
    ix = int((x - ox) / res)
    iy = int((y - oy) / res)
    if ix < 0 or iy < 0 or ix >= msg.info.width or iy >= msg.info.height:
        return f"OUTSIDE frame={msg.header.frame_id} base=({x:.2f},{y:.2f})"
    idx = iy * msg.info.width + ix
    return (
        f"cost={msg.data[idx]} frame={msg.header.frame_id} "
        f"cell=({ix},{iy}) base=({x:.2f},{y:.2f})"
    )


def costmap_cb(topic):
    def _cb(msg):
        counts[topic] += 1
        value = cost_at_base(msg)
        last_cost[topic] = value
        if counts[topic] <= 3 or "cost=100" in value or "TF_FAIL" in value:
            print(
                f"{topic} #{counts[topic]}: "
                f"{msg.info.width}x{msg.info.height} res={msg.info.resolution:.3f} {value}"
            )
    return _cb


node.create_subscription(PoseStamped, "/goal_pose", pose_cb, 10)
node.create_subscription(Path, "/plan", plan_cb("/plan"), 10)
node.create_subscription(Path, "/local_plan", plan_cb("/local_plan"), 10)
node.create_subscription(Twist, "/cmd_vel_nav", twist_cb("/cmd_vel_nav"), 10)
node.create_subscription(Twist, "/cmd_vel", twist_cb("/cmd_vel"), 10)
node.create_subscription(OdomInfo, "/rtabmap/odom_info", odom_info_cb, sensor_qos)
node.create_subscription(
    GoalStatusArray,
    "/navigate_to_pose/_action/status",
    lambda msg: print_status_line("/navigate_to_pose/_action/status", msg),
    10,
)
node.create_subscription(
    GoalStatusArray,
    "/compute_path_to_pose/_action/status",
    lambda msg: print_status_line("/compute_path_to_pose/_action/status", msg),
    10,
)
node.create_subscription(
    GoalStatusArray,
    "/follow_path/_action/status",
    lambda msg: print_status_line("/follow_path/_action/status", msg),
    10,
)
node.create_subscription(OccupancyGrid, "/local_costmap/costmap", costmap_cb("/local_costmap/costmap"), 10)
node.create_subscription(OccupancyGrid, "/global_costmap/costmap", costmap_cb("/global_costmap/costmap"), map_qos)


def poll_lifecycle():
    names = [
        "/map_server",
        "/controller_server",
        "/planner_server",
        "/bt_navigator",
        "/velocity_smoother",
    ]
    print("=== lifecycle probe ===")
    for name in names:
        client = node.create_client(GetState, f"{name}/get_state")
        if not client.wait_for_service(timeout_sec=1.0):
            print(f"{name}: NO_SERVICE")
            continue
        future = client.call_async(GetState.Request())
        rclpy.spin_until_future_complete(node, future, timeout_sec=2.0)
        if future.done() and future.result() is not None:
            state = future.result().current_state
            print(f"{name}: {state.label} [{state.id}]")
        else:
            print(f"{name}: NO_RESPONSE")


def poll_tf():
    global last_map_tf_numeric
    for target, source in [("map", "base_footprint"), ("odom", "base_footprint")]:
        key = f"{target}->{source}"
        try:
            tf = tf_buffer.lookup_transform(target, source, rclpy.time.Time())
            t = tf.transform.translation
            q = tf.transform.rotation
            yaw = math.degrees(yaw_from_quat(q))
            line = f"x={t.x:.3f} y={t.y:.3f} yaw={yaw:.1f}deg"
            last_tf[key] = line
            if target == "map":
                last_map_tf_numeric = (t.x, t.y, math.radians(yaw))
            print(f"tf {key}: {line}")
        except Exception as exc:
            last_tf[key] = f"FAIL({type(exc).__name__})"
            print(f"tf {key}: {last_tf[key]}")


poll_lifecycle()
end = time.time() + watch_seconds
next_tf = 0.0
while time.time() < end:
    rclpy.spin_once(node, timeout_sec=0.1)
    now = time.time()
    if now >= next_tf:
        poll_tf()
        next_tf = now + 2.0

print("=== summary ===")
for key in sorted(counts):
    print(f"{key}: {counts[key]}")
for key in sorted(nonzero_twists):
    print(f"{key} nonzero: {nonzero_twists[key]}")
print(f"last map->base_footprint: {last_tf.get('map->base_footprint', 'none')}")
print(f"last odom->base_footprint: {last_tf.get('odom->base_footprint', 'none')}")
for key in sorted(last_cost):
    print(f"last {key}: {last_cost[key]}")
if last_odom_health is not None:
    print(
        "last odom_info: "
        f"lost={last_odom_health.lost} matches={last_odom_health.matches} "
        f"inliers={last_odom_health.inliers} features={last_odom_health.features}"
    )
if first_nonzero_cmd_tf is not None and last_map_tf_numeric is not None:
    dx = last_map_tf_numeric[0] - first_nonzero_cmd_tf[0]
    dy = last_map_tf_numeric[1] - first_nonzero_cmd_tf[1]
    dist = math.hypot(dx, dy)
    dyaw_deg = math.degrees(angle_diff(last_map_tf_numeric[2], first_nonzero_cmd_tf[2]))
    print(
        "pose delta after first nonzero /cmd_vel: "
        f"dist={dist:.3f}m dyaw={dyaw_deg:.1f}deg"
    )

follow_values = last_statuses.get("/follow_path/_action/status", [])
nav_values = last_statuses.get("/navigate_to_pose/_action/status", [])
if nonzero_twists["/cmd_vel"] > 0:
    print("[DIAG] Nonzero /cmd_vel reached the motor bridge topic.")
    if first_nonzero_cmd_tf is not None and last_map_tf_numeric is not None:
        dx = last_map_tf_numeric[0] - first_nonzero_cmd_tf[0]
        dy = last_map_tf_numeric[1] - first_nonzero_cmd_tf[1]
        dist = math.hypot(dx, dy)
        dyaw_deg = abs(math.degrees(angle_diff(last_map_tf_numeric[2], first_nonzero_cmd_tf[2])))
        if dist < 0.03 and dyaw_deg < 3.0:
            print(
                "[DIAG] /cmd_vel was nonzero, but map->base_footprint barely changed. "
                "Focus on RTAB-Map odometry tracking, camera view, or motor command scaling."
            )
    print("[DIAG] If the robot did not move, focus on motor bridge power/mapping or physical traction, not RViz goal wiring.")
elif counts["/goal_pose"] == 0:
    print("[DIAG] No /goal_pose was observed. RViz goal tool did not publish during the watch window.")
elif counts["/plan"] == 0:
    print("[DIAG] Goal arrived, but no /plan arrived. Focus on planner/global costmap/map validity.")
elif counts["/local_plan"] == 0 and counts["/cmd_vel_nav"] == 0:
    print(
        "[DIAG] Global plan exists, but controller produced no local plan and no /cmd_vel_nav. "
        "Focus on FollowPath/DWB, local costmap, robot footprint, and DWB velocity limits."
    )
elif counts["/cmd_vel_nav"] > 0 and counts["/cmd_vel"] == 0:
    print("[DIAG] Controller output exists, but velocity_smoother did not forward /cmd_vel.")
elif counts["/cmd_vel"] > 0:
    print("[DIAG] /cmd_vel was observed, but only zero commands were published.")

if 6 in follow_values:
    print("[DIAG] /follow_path reported ABORTED. This usually means DWB found no valid trajectory.")
if 6 in nav_values:
    print("[DIAG] /navigate_to_pose reported ABORTED. Inspect /follow_path and controller_server logs.")

node.destroy_node()
rclpy.shutdown()
PY
