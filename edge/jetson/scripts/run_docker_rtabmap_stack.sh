#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "${SCRIPT_DIR}/lib_jetson_docker.sh"

PRESET_REF="${1:-light}"

jetson_docker_ensure_access
jetson_docker_prepare_env_file
jetson_docker_load_preset "${PRESET_REF}"
jetson_docker_export_defaults

echo "[INFO] Starting Docker RTAB-Map stack in detached mode"
echo "[INFO] preset=${JETSON_ACTIVE_PRESET}"
echo "[INFO] color_profile=${JETSON_CAMERA_COLOR_PROFILE}"
echo "[INFO] depth_profile=${JETSON_CAMERA_DEPTH_PROFILE}"
echo "[INFO] detection_rate=${JETSON_RTABMAP_DETECTION_RATE}"
echo "[INFO] queue_size=${JETSON_RTABMAP_QUEUE_SIZE}"

export JETSON_RTABMAP_ODOM_ARGS="$(jetson_docker_resolve_odom_args "${JETSON_RTABMAP_ODOM_PROFILE}")"

jetson_docker_compose up -d --force-recreate jetson-vslam-camera
sleep 4
jetson_docker_compose up -d --force-recreate --no-deps jetson-vslam-rtabmap

echo "[INFO] Docker backend is running."
echo "[INFO] Follow logs with:"
echo "  docker compose --env-file ${JETSON_DOCKER_ENV_FILE} -f ${JETSON_DOCKER_DIR}/compose.yaml logs -f jetson-vslam-camera jetson-vslam-rtabmap"
echo "[INFO] This branch verifies the Docker backend and benchmark flow."
echo "[INFO] Host GUI execution is handled by the separate RTAB-Map GUI guide/branch."
