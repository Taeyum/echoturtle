#!/usr/bin/env bash
set -eo pipefail

JETSON_HOST="${JETSON_HOST:-172.20.10.2}"
JETSON_USER="${JETSON_USER:-jetson}"
JETSON_WS="${JETSON_WS:-/home/jetson/S14P31C205/edge/jetson/ros2_ws}"
REMOTE_LOG="${REMOTE_LOG:-/tmp/duri_nav/nav2.log}"
ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-14}"
ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"

usage() {
  cat <<'USAGE'
Usage:
  tail_jetson_nav2_debug.sh [--host IP] [--log PATH]

Run from the laptop. It opens an SSH command on the Jetson and prints:
  - relevant ROS/Nav2 processes
  - lifecycle states
  - action/topic wiring
  - recent Nav2 controller/planner error lines
  - last lines of the Nav2 log
USAGE
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --host)
      JETSON_HOST="${2:?missing host after --host}"
      shift 2
      ;;
    --log)
      REMOTE_LOG="${2:?missing log path after --log}"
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

ssh -T "${JETSON_USER}@${JETSON_HOST}" \
  "JETSON_WS='${JETSON_WS}' REMOTE_LOG='${REMOTE_LOG}' ROS_DOMAIN_ID='${ROS_DOMAIN_ID}' ROS_LOCALHOST_ONLY='${ROS_LOCALHOST_ONLY}' bash -s" <<'REMOTE'
set -eo pipefail
cd "${JETSON_WS}"
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID
export ROS_LOCALHOST_ONLY

echo "=== env ==="
echo "ROS_DOMAIN_ID=${ROS_DOMAIN_ID}"
echo "ROS_LOCALHOST_ONLY=${ROS_LOCALHOST_ONLY}"
echo

echo "=== processes ==="
pgrep -af "controller_server|planner_server|bt_navigator|velocity_smoother|behavior_server|waypoint_follower|smoother_server|lifecycle_manager|map_server|cmd_vel_to_motor|rtabmap|rgbd_odometry|realsense" || true
echo

echo "=== lifecycle ==="
for node in /map_server /controller_server /planner_server /bt_navigator /velocity_smoother; do
  printf "%s " "${node}"
  timeout 5 ros2 lifecycle get "${node}" || echo NO_RESPONSE
done
echo

echo "=== action/topic wiring ==="
ros2 action info /navigate_to_pose || true
echo
ros2 action info /follow_path || true
echo
ros2 topic info /cmd_vel -v | grep -E "Publisher count|Subscription count|Node name: (velocity_smoother|cmd_vel_to_motor|behavior_server)" || true
echo

echo "=== recent nav2 error lines ==="
if [[ -f "${REMOTE_LOG}" ]]; then
  tr -d '\000' < "${REMOTE_LOG}" | grep -nEi "abort|failed|error|exception|no valid|trajectory|follow_path|controller|costmap|transform|cmd_vel" | tail -n 220 || true
else
  echo "No log file: ${REMOTE_LOG}"
fi
echo

echo "=== tail ${REMOTE_LOG} ==="
if [[ -f "${REMOTE_LOG}" ]]; then
  tr -d '\000' < "${REMOTE_LOG}" | tail -n 180
fi
REMOTE
