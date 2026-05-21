#!/usr/bin/env bash

_laptop_ros_distro="${ROS_DISTRO:-humble}"
_laptop_ros_setup="/opt/ros/${_laptop_ros_distro}/setup.bash"

if [[ ! -f "${_laptop_ros_setup}" ]]; then
  echo "[ERROR] ROS setup file not found: ${_laptop_ros_setup}" >&2
  echo "[ERROR] Install ROS 2 ${_laptop_ros_distro} or set ROS_DISTRO before sourcing this file." >&2
  return 1 2>/dev/null || exit 1
fi

_laptop_had_nounset=0
case "$-" in
  *u*) _laptop_had_nounset=1 && set +u ;;
esac

# shellcheck disable=SC1090
source "${_laptop_ros_setup}"

if [[ "${_laptop_had_nounset}" -eq 1 ]]; then
  set -u
fi

export ROS_DISTRO="${_laptop_ros_distro}"
export ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-0}"
export ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"

echo "[INFO] laptop ROS environment"
echo "[INFO] ROS_DISTRO=${ROS_DISTRO}"
echo "[INFO] ROS_DOMAIN_ID=${ROS_DOMAIN_ID}"
echo "[INFO] ROS_LOCALHOST_ONLY=${ROS_LOCALHOST_ONLY}"
