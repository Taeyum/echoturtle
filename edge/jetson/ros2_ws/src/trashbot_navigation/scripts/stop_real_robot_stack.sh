#!/usr/bin/env bash
set -u

try_pkill() {
  local signal="$1"
  local pattern="$2"

  pkill "-${signal}" -f "${pattern}" 2>/dev/null || true

  if command -v sudo >/dev/null 2>&1 && sudo -n true 2>/dev/null; then
    sudo pkill "-${signal}" -f "${pattern}" 2>/dev/null || true
  fi
}

stop_docker_camera() {
  docker stop jetson-vslam-camera 2>/dev/null || true

  if command -v sudo >/dev/null 2>&1 && sudo -n true 2>/dev/null; then
    sudo docker stop jetson-vslam-camera 2>/dev/null || true
  fi
}

main() {
  local include_docker_camera="false"

  for arg in "$@"; do
    case "${arg}" in
      --include-docker-camera)
        include_docker_camera="true"
        ;;
      *)
        echo "[WARN] unknown argument ignored: ${arg}" >&2
        ;;
    esac
  done

  echo "[INFO] stopping real robot ROS stack..."

  local pattern
  pattern='[c]md_vel_to_motor.py|[t]eleop_mari_keyboard.py|[s]erver.py|MDD10A|manual|motor'
  try_pkill INT "${pattern}"

  pattern='[r]tabmap|[r]gbd_odometry|[d]uri_real_robot_bringup|[d]uri_nav2_real_bringup|[n]av2|[m]ap_server|[c]ontroller_server|[p]lanner_server|[b]t_navigator|[v]elocity_smoother|[b]ehavior_server|[w]aypoint_follower|[s]moother_server|[l]ifecycle_manager|[r]obot_state_publisher|[j]oint_state_publisher|[s]tatic_transform_publisher'
  try_pkill INT "${pattern}"

  pattern='[r]viz2|[t]f2_echo|ros2 topic echo|ros2 action send_goal'
  try_pkill INT "${pattern}"

  sleep 2

  pattern='[c]md_vel_to_motor.py|[t]eleop_mari_keyboard.py|[s]erver.py|MDD10A|manual|motor'
  try_pkill KILL "${pattern}"

  pattern='[r]tabmap|[r]gbd_odometry|[d]uri_real_robot_bringup|[d]uri_nav2_real_bringup|[n]av2|[m]ap_server|[c]ontroller_server|[p]lanner_server|[b]t_navigator|[v]elocity_smoother|[b]ehavior_server|[w]aypoint_follower|[s]moother_server|[l]ifecycle_manager|[r]obot_state_publisher|[j]oint_state_publisher|[s]tatic_transform_publisher'
  try_pkill KILL "${pattern}"

  if [[ "${include_docker_camera}" == "true" ]]; then
    stop_docker_camera
  fi

  echo "[INFO] stop request finished."
  echo "[INFO] If GPIO is still busy, rerun this launch with sudo -E."
}

main "$@"
