#!/usr/bin/env bash
set -eo pipefail

WORKSPACE="${WORKSPACE:-/home/ssafy/my_ws/git_lab/S14P31C205/edge/jetson/ros2_ws}"
ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-14}"
ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"

restart="false"

for arg in "$@"; do
  case "${arg}" in
    --restart)
      restart="true"
      ;;
    *)
      echo "[WARN] unknown argument ignored: ${arg}" >&2
      ;;
  esac
done

if [[ "${restart}" == "true" ]]; then
  pkill -INT -f '[r]viz2|[d]uri_real_laptop_monitor.launch.py' 2>/dev/null || true
  sleep 2
  pkill -KILL -f '[r]viz2|[d]uri_real_laptop_monitor.launch.py' 2>/dev/null || true
fi

cd "${WORKSPACE}"
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID
export ROS_LOCALHOST_ONLY

echo "[INFO] ROS_DOMAIN_ID=${ROS_DOMAIN_ID}"
echo "[INFO] ROS_LOCALHOST_ONLY=${ROS_LOCALHOST_ONLY}"
echo "[INFO] launching laptop RViz monitor..."
exec ros2 launch trashbot_navigation duri_real_laptop_monitor.launch.py
