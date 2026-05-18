#!/usr/bin/env bash
set -eo pipefail

JETSON_HOST="${JETSON_HOST:-172.20.10.2}"
JETSON_USER="${JETSON_USER:-jetson}"
JETSON_WS="${JETSON_WS:-/home/jetson/S14P31C205/edge/jetson/ros2_ws}"
REMOTE_LOG="${REMOTE_LOG:-/tmp/duri_nav/nav2.log}"
ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-14}"
ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"
LOG_LEVEL="${LOG_LEVEL:-debug}"

usage() {
  cat <<'USAGE'
Usage:
  restart_jetson_nav2_debug.sh [--host IP] [--log-level debug|info]

Run from the laptop. It restarts only Nav2 navigation nodes on the Jetson,
leaving camera, RTAB-Map, robot TF, map_server, and motor bridge untouched.
USAGE
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --host)
      JETSON_HOST="${2:?missing host after --host}"
      shift 2
      ;;
    --log-level)
      LOG_LEVEL="${2:?missing level after --log-level}"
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
  "JETSON_WS='${JETSON_WS}' REMOTE_LOG='${REMOTE_LOG}' ROS_DOMAIN_ID='${ROS_DOMAIN_ID}' ROS_LOCALHOST_ONLY='${ROS_LOCALHOST_ONLY}' LOG_LEVEL='${LOG_LEVEL}' bash -s" <<'REMOTE'
set -eo pipefail

cd "${JETSON_WS}"
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID
export ROS_LOCALHOST_ONLY

mkdir -p "$(dirname "${REMOTE_LOG}")"
: > "${REMOTE_LOG}"

pkill -INT -f '[c]ontroller_server|[p]lanner_server|[b]t_navigator|[v]elocity_smoother|[b]ehavior_server|[w]aypoint_follower|[s]moother_server|[l]ifecycle_manager_navigation' || true
sleep 2
pkill -9 -f '[c]ontroller_server|[p]lanner_server|[b]t_navigator|[v]elocity_smoother|[b]ehavior_server|[w]aypoint_follower|[s]moother_server|[l]ifecycle_manager_navigation' || true

PARAM="${JETSON_WS}/src/trashbot_navigation/config/nav2_duri_real.yaml"

nohup bash -lc "
cd '${JETSON_WS}'
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID='${ROS_DOMAIN_ID}'
export ROS_LOCALHOST_ONLY='${ROS_LOCALHOST_ONLY}'
ros2 launch nav2_bringup navigation_launch.py \
  use_sim_time:=false \
  autostart:=true \
  params_file:='${PARAM}' \
  use_composition:=False \
  use_respawn:=False \
  log_level:='${LOG_LEVEL}'
" > "${REMOTE_LOG}" 2>&1 &

echo "nav2_pid=$!"
echo "nav2_log=${REMOTE_LOG}"
sleep 10

echo "=== lifecycle ==="
for node in /controller_server /planner_server /bt_navigator /velocity_smoother; do
  printf "%s " "${node}"
  timeout 6 ros2 lifecycle get "${node}" || echo NO_RESPONSE
done

echo "=== cmd_vel wiring ==="
ros2 topic info /cmd_vel -v | grep -E "Publisher count|Subscription count|Node name: (velocity_smoother|cmd_vel_to_motor|behavior_server)" || true

echo "=== nav2 recent log ==="
tr -d '\000' < "${REMOTE_LOG}" | tail -n 80 || true
REMOTE
