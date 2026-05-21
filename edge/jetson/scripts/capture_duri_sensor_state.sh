#!/usr/bin/env bash
set -euo pipefail

OUT_DIR="${1:-/tmp/duri_sensor_state}"
DURATION="${DURATION:-5}"

mkdir -p "$OUT_DIR"

{
  echo "# Duri Sensor State Check"
  date -Is
  echo
  echo "HOSTNAME=$(hostname)"
  echo "ROS_DOMAIN_ID=${ROS_DOMAIN_ID:-}"
  echo "RMW_IMPLEMENTATION=${RMW_IMPLEMENTATION:-}"
  echo "ROS_DISTRO=${ROS_DISTRO:-}"
} > "$OUT_DIR/00_env.txt"

ros2 node list | sort > "$OUT_DIR/01_node_list.txt" 2>&1 || true
ros2 topic list -t | sort > "$OUT_DIR/02_topic_list.txt" 2>&1 || true

{
  echo "# Topic info"
  date -Is
  for topic in /cmd_vel /odom /imu/data /tf /tf_static \
    /camera/camera/color/camera_info \
    /camera/camera/color/image_raw \
    /camera/camera/aligned_depth_to_color/camera_info \
    /camera/camera/aligned_depth_to_color/image_raw \
    /camera/camera/depth/color/points; do
    echo
    echo "## $topic"
    ros2 topic info "$topic" -v || true
  done
} > "$OUT_DIR/03_topic_info.txt" 2>&1

{
  echo "# Topic samples"
  date -Is
  for topic in /odom /imu/data \
    /camera/camera/color/camera_info \
    /camera/camera/aligned_depth_to_color/camera_info; do
    echo
    echo "## $topic"
    timeout "$DURATION" ros2 topic echo "$topic" --once || true
  done
} > "$OUT_DIR/04_topic_samples.txt" 2>&1

{
  echo "# Topic rates"
  date -Is
  for topic in /odom /imu/data \
    /camera/camera/color/image_raw \
    /camera/camera/aligned_depth_to_color/image_raw \
    /camera/camera/depth/color/points; do
    echo
    echo "## $topic"
    timeout "$DURATION" ros2 topic hz "$topic" || true
  done
} > "$OUT_DIR/05_topic_hz.txt" 2>&1

{
  echo "# TF echo"
  date -Is
  for frames in "odom base_footprint" "base_footprint base_link" "base_link camera_link" "base_link imu_link"; do
    set -- $frames
    echo
    echo "## $1 -> $2"
    timeout "$DURATION" ros2 run tf2_ros tf2_echo "$1" "$2" || true
  done
} > "$OUT_DIR/06_tf_echo.txt" 2>&1

echo "Saved Duri sensor state evidence to $OUT_DIR"
