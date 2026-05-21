#!/usr/bin/env bash

set -eo pipefail

DB_PATH="${1:-$HOME/.ros/rtabmap/mari_multisession.db}"
DETECTION_RATE="${2:-3}"

if [[ -f /opt/ros/humble/setup.bash ]]; then
  # shellcheck disable=SC1091
  source /opt/ros/humble/setup.bash
fi

JETSON_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ROS_WS="${JETSON_ROOT}/ros2_ws"

if [[ -f "${ROS_WS}/install/setup.bash" ]]; then
  # shellcheck disable=SC1091
  source "${ROS_WS}/install/setup.bash"
fi

set -u

mkdir -p "$(dirname "${DB_PATH}")"

echo "[INFO] RTAB-Map multi-session record mode"
echo "[INFO] database_path=${DB_PATH}"
echo "[INFO] delete_db_on_start=true"
echo "[INFO] detection_rate=${DETECTION_RATE}"
echo "[WARN] Existing DB at this path will be replaced."

exec ros2 launch trashbot_description mari_rtabmap_realsense_light_encoder_imu.launch.py \
  database_path:="${DB_PATH}" \
  delete_db_on_start:=true \
  detection_rate:="${DETECTION_RATE}" \
  rtabmap_viz:=true
