#!/usr/bin/env bash
set -eo pipefail

cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
source /opt/ros/humble/setup.bash
source install/setup.bash

export ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-14}"
export ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"
export FASTDDS_BUILTIN_TRANSPORTS="${FASTDDS_BUILTIN_TRANSPORTS:-UDPv4}"

cmd_vel_topic="${DURI_CMD_VEL_TOPIC:-/cmd_vel}"
max_motor_speed="${DURI_MAX_MOTOR_SPEED:-0.10}"
min_motor_speed="${DURI_MIN_MOTOR_SPEED:-0.075}"
max_linear_speed="${DURI_MAX_LINEAR_SPEED_MPS:-0.04}"
max_angular_speed="${DURI_MAX_ANGULAR_SPEED_RADPS:-0.04}"
cmd_timeout="${DURI_CMD_TIMEOUT_S:-0.4}"

echo "[INFO] ROS_DOMAIN_ID=${ROS_DOMAIN_ID}"
echo "[INFO] ROS_LOCALHOST_ONLY=${ROS_LOCALHOST_ONLY}"
echo "[INFO] FASTDDS_BUILTIN_TRANSPORTS=${FASTDDS_BUILTIN_TRANSPORTS}"
echo "[INFO] Bridging ${cmd_vel_topic} to Duri motors"
echo "[INFO] motor_speed=[${min_motor_speed}, ${max_motor_speed}] cmd_max=[${max_linear_speed} m/s, ${max_angular_speed} rad/s]"

exec sudo -S -p '' -E bash -lc "
  cd /home/jetson/S14P31C205/edge/jetson/ros2_ws
  source /opt/ros/humble/setup.bash
  source install/setup.bash
  export ROS_DOMAIN_ID='${ROS_DOMAIN_ID}'
  export ROS_LOCALHOST_ONLY='${ROS_LOCALHOST_ONLY}'
  export FASTDDS_BUILTIN_TRANSPORTS='${FASTDDS_BUILTIN_TRANSPORTS}'
  exec ros2 run trashbot_localization cmd_vel_to_motor.py --ros-args \
    -p cmd_vel_topic:='${cmd_vel_topic}' \
    -p max_motor_speed:=${max_motor_speed} \
    -p min_motor_speed:=${min_motor_speed} \
    -p max_linear_speed_mps:=${max_linear_speed} \
    -p max_angular_speed_radps:=${max_angular_speed} \
    -p cmd_timeout_s:=${cmd_timeout}
"
