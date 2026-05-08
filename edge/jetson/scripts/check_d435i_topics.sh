#!/usr/bin/env bash

set -eo pipefail

if [[ -f /opt/ros/humble/setup.bash ]]; then
  # shellcheck disable=SC1091
  source /opt/ros/humble/setup.bash
fi

export ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-0}"
export ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"

echo "[INFO] ROS_DOMAIN_ID=${ROS_DOMAIN_ID}"
echo "[INFO] ROS_LOCALHOST_ONLY=${ROS_LOCALHOST_ONLY}"
echo

echo "[INFO] Listing /camera related topics"
ros2 topic list | grep '^/camera' || true

echo
echo "[INFO] Checking required RealSense RGB-D topics"
missing=0
for topic in \
  /camera/camera/color/image_raw \
  /camera/camera/color/camera_info \
  /camera/camera/depth/image_rect_raw \
  /camera/camera/depth/camera_info \
  /camera/camera/aligned_depth_to_color/image_raw
do
  if ros2 topic list | grep -qx "${topic}"; then
    echo "[OK] ${topic}"
  else
    echo "[MISS] ${topic}"
    missing=1
  fi
done

if [[ "${missing}" -ne 0 ]]; then
  echo
  echo "[ERROR] Required RealSense RGB-D topics are missing on the Jetson."
  exit 1
fi

echo
echo "[OK] Required RealSense RGB-D topics are visible."
