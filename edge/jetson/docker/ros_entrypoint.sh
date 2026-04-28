#!/usr/bin/env bash

set -e

if [[ -f /opt/ros/humble/setup.bash ]]; then
  # shellcheck disable=SC1091
  source /opt/ros/humble/setup.bash
fi

if [[ -f /workspace/edge/jetson/ros2_ws/install/setup.bash ]]; then
  # shellcheck disable=SC1091
  source /workspace/edge/jetson/ros2_ws/install/setup.bash
fi

exec "$@"
