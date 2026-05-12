#!/usr/bin/env bash
set -euo pipefail

OUT_DIR="${1:-/tmp/duri_ros2_network_check}"
PEER_HOST="${2:-}"
DURATION="${DURATION:-5}"

mkdir -p "$OUT_DIR"

{
  echo "# ROS 2 Network Discovery Check"
  date -Is
  echo
  echo "HOSTNAME=$(hostname)"
  echo "ROS_DOMAIN_ID=${ROS_DOMAIN_ID:-}"
  echo "RMW_IMPLEMENTATION=${RMW_IMPLEMENTATION:-}"
  echo "ROS_DISTRO=${ROS_DISTRO:-}"
  echo
  echo "## IP addresses"
  ip -brief addr || true
  echo
  echo "## Routes"
  ip route || true
} > "$OUT_DIR/00_network_env.txt"

if [[ -n "$PEER_HOST" ]]; then
  {
    echo "# Peer Ping: $PEER_HOST"
    date -Is
    ping -c 4 "$PEER_HOST"
  } > "$OUT_DIR/01_peer_ping.txt" 2>&1 || true
fi

{
  echo "# ROS daemon status"
  date -Is
  ros2 daemon status || true
} > "$OUT_DIR/02_ros_daemon_status.txt" 2>&1

{
  echo "# ROS node list"
  date -Is
  ros2 node list | sort
} > "$OUT_DIR/03_node_list.txt" 2>&1 || true

{
  echo "# ROS topic list"
  date -Is
  ros2 topic list -t | sort
} > "$OUT_DIR/04_topic_list.txt" 2>&1 || true

{
  echo "# Core topic info"
  date -Is
  for topic in /cmd_vel /odom /imu/data /tf /tf_static \
    /camera/camera/color/image_raw \
    /camera/camera/aligned_depth_to_color/image_raw \
    /camera/camera/depth/color/points; do
    echo
    echo "## $topic"
    ros2 topic info "$topic" -v || true
  done
} > "$OUT_DIR/05_core_topic_info.txt" 2>&1

{
  echo "# Core topic hz"
  date -Is
  for topic in /odom /imu/data \
    /camera/camera/color/image_raw \
    /camera/camera/aligned_depth_to_color/image_raw \
    /camera/camera/depth/color/points; do
    echo
    echo "## $topic"
    timeout "$DURATION" ros2 topic hz "$topic" || true
  done
} > "$OUT_DIR/06_core_topic_hz.txt" 2>&1

echo "Saved ROS 2 network discovery evidence to $OUT_DIR"
