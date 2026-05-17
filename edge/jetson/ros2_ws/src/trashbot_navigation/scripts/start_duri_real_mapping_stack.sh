#!/usr/bin/env bash
set -eo pipefail

usage() {
  cat <<'EOF'
Usage:
  start_duri_real_mapping_stack.sh [--no-stop] [--db PATH] [--camera-pitch RAD]

Starts the Duri real RGB-D RTAB-Map mapping stack on the robot.
This is for building/checking a new map, not for Nav2 goal driving.
EOF
}

stop_first="true"
camera_pitch="0.436332"
stamp="$(date +%Y%m%d_%H%M%S)"
database_path="/home/jetson/.ros/rtabmap/duri_mapping_${stamp}.db"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --no-stop)
      stop_first="false"
      shift
      ;;
    --db)
      database_path="${2:?--db requires a path}"
      shift 2
      ;;
    --camera-pitch)
      camera_pitch="${2:?--camera-pitch requires radians}"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "[ERROR] unknown argument: $1" >&2
      usage >&2
      exit 2
      ;;
  esac
done

cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash
export ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-14}"
export ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"

if [[ "${stop_first}" == "true" ]]; then
  timeout 3 ros2 topic pub --once /cmd_vel geometry_msgs/msg/Twist '{}' >/dev/null 2>&1 || true
  if [[ -x src/trashbot_navigation/scripts/stop_real_robot_stack.sh ]]; then
    src/trashbot_navigation/scripts/stop_real_robot_stack.sh --include-docker-camera || true
  fi
fi

mkdir -p "$(dirname "${database_path}")"

echo "[INFO] ROS_DOMAIN_ID=${ROS_DOMAIN_ID}"
echo "[INFO] ROS_LOCALHOST_ONLY=${ROS_LOCALHOST_ONLY}"
echo "[INFO] database_path=${database_path}"
echo "[INFO] camera_pitch=${camera_pitch}"
echo "[INFO] Starting Duri real mapping stack..."

ros2 launch trashbot_navigation duri_real_robot_bringup.launch.py \
  start_camera:=true \
  start_robot_tf:=true \
  start_rtabmap:=true \
  rtabmap_localization:=false \
  database_path:="${database_path}" \
  start_map_server:=false \
  start_nav2:=false \
  start_motor_bridge:=false \
  color_profile:=424x240x15 \
  depth_profile:=424x240x15 \
  camera_preset:=light \
  camera_pitch:="${camera_pitch}" \
  detection_rate:=1 \
  max_features:=800 \
  topic_queue_size:=30 \
  sync_queue_size:=30 \
  approx_sync_max_interval:=0.20
