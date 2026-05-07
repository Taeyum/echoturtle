#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LAPTOP_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

# shellcheck disable=SC1091
source "${LAPTOP_DIR}/env.sh"

echo
echo "[INFO] Resetting ROS daemon"
ros2 daemon stop >/dev/null 2>&1 || true
ros2 daemon start >/dev/null
sleep "${ROS_DAEMON_SETTLE_SECONDS:-2}"

echo
echo "[INFO] ROS network settings"
echo "ROS_DOMAIN_ID=${ROS_DOMAIN_ID}"
echo "ROS_LOCALHOST_ONLY=${ROS_LOCALHOST_ONLY}"

echo
echo "[INFO] /camera topics visible from laptop"
ros2 topic list | grep '^/camera' || true

echo
echo "[INFO] Required Jetson D435i topics"
missing=0
for topic in \
  /camera/camera/color/image_raw \
  /camera/camera/color/camera_info \
  /camera/camera/aligned_depth_to_color/image_raw
do
  if ros2 topic list | grep -qx "${topic}"; then
    echo "[OK] ${topic}"
  else
    echo "[MISS] ${topic}"
    missing=1
  fi
done

if [[ "${CHECK_HZ:-false}" == "true" ]]; then
  echo
  echo "[INFO] Sampling topic rates"
  for topic in \
    /camera/camera/color/image_raw \
    /camera/camera/aligned_depth_to_color/image_raw
  do
    echo
    echo "[INFO] ros2 topic hz ${topic}"
    timeout "${CHECK_HZ_TIMEOUT_SECONDS:-8}" ros2 topic hz "${topic}" || true
  done
fi

if [[ "${missing}" -ne 0 ]]; then
  echo
  echo "[ERROR] Required camera topics are missing on the laptop."
  echo "[ERROR] Check Jetson camera container, ROS_DOMAIN_ID, ROS_LOCALHOST_ONLY, and network discovery."
  exit 1
fi

echo
echo "[OK] Required camera topics are visible."
