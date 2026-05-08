#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LAPTOP_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

# shellcheck disable=SC1091
source "${LAPTOP_DIR}/env.sh"

RGB_TOPIC="${RGB_TOPIC:-/camera/camera/color/image_raw}"
DEPTH_TOPIC="${DEPTH_TOPIC:-/camera/camera/aligned_depth_to_color/image_raw}"
CAMERA_INFO_TOPIC="${CAMERA_INFO_TOPIC:-/camera/camera/color/camera_info}"
FRAME_ID="${FRAME_ID:-camera_link}"
RTABMAP_DB_PATH="${RTABMAP_DB_PATH:-/tmp/laptop_jetson_camera_rtabmap.db}"
RTABMAP_DETECTION_RATE="${RTABMAP_DETECTION_RATE:-2}"
RTABMAP_QUEUE_SIZE="${RTABMAP_QUEUE_SIZE:-15}"
APPROX_SYNC_MAX_INTERVAL="${APPROX_SYNC_MAX_INTERVAL:-0.05}"
DELETE_DB_ON_START="${DELETE_DB_ON_START:-true}"

rtabmap_args="--Rtabmap/DetectionRate ${RTABMAP_DETECTION_RATE}"
if [[ "${DELETE_DB_ON_START}" == "true" ]]; then
  rtabmap_args="--delete_db_on_start ${rtabmap_args}"
fi
if [[ -n "${RTABMAP_EXTRA_ARGS:-}" ]]; then
  rtabmap_args="${rtabmap_args} ${RTABMAP_EXTRA_ARGS}"
fi

echo "[INFO] Starting laptop RTAB-Map from Jetson D435i topics"
echo "[INFO] RGB_TOPIC=${RGB_TOPIC}"
echo "[INFO] DEPTH_TOPIC=${DEPTH_TOPIC}"
echo "[INFO] CAMERA_INFO_TOPIC=${CAMERA_INFO_TOPIC}"
echo "[INFO] FRAME_ID=${FRAME_ID}"
echo "[INFO] RTABMAP_DB_PATH=${RTABMAP_DB_PATH}"
echo "[INFO] DELETE_DB_ON_START=${DELETE_DB_ON_START}"

exec ros2 launch rtabmap_launch rtabmap.launch.py \
  rgb_topic:="${RGB_TOPIC}" \
  depth_topic:="${DEPTH_TOPIC}" \
  camera_info_topic:="${CAMERA_INFO_TOPIC}" \
  frame_id:="${FRAME_ID}" \
  approx_sync:=true \
  approx_sync_max_interval:="${APPROX_SYNC_MAX_INTERVAL}" \
  qos_image:=2 \
  qos_camera_info:=2 \
  topic_queue_size:="${RTABMAP_QUEUE_SIZE}" \
  sync_queue_size:="${RTABMAP_QUEUE_SIZE}" \
  queue_size:="${RTABMAP_QUEUE_SIZE}" \
  database_path:="${RTABMAP_DB_PATH}" \
  wait_imu_to_init:=false \
  rtabmap_viz:=true \
  rviz:=false \
  rtabmap_args:="${rtabmap_args}"
