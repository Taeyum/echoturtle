#!/usr/bin/env bash

set -eo pipefail

if [[ -f /opt/ros/humble/setup.bash ]]; then
  # shellcheck disable=SC1091
  source /opt/ros/humble/setup.bash
fi

echo "[INFO] Listing /camera related topics"
ros2 topic list | grep '^/camera' || true

echo
echo "[INFO] Checking core D435i topics"
for topic in \
  /camera/camera/color/image_raw \
  /camera/camera/depth/image_rect_raw \
  /camera/camera/color/camera_info \
  /camera/camera/depth/camera_info \
  /camera/camera/gyro/sample \
  /camera/camera/accel/sample \
  /camera/camera/imu
do
  if ros2 topic list | grep -qx "${topic}"; then
    echo "[OK] ${topic}"
  else
    echo "[MISS] ${topic}"
  fi
done
