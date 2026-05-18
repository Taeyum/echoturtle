#!/usr/bin/env bash
set -eo pipefail

watch_seconds="20"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --watch)
      watch_seconds="${2:?--watch requires seconds}"
      shift 2
      ;;
    -h|--help)
      echo "Usage: check_laptop_duri_mapping_stack.sh [--watch SECONDS]"
      exit 0
      ;;
    *)
      echo "[ERROR] unknown argument: $1" >&2
      exit 2
      ;;
  esac
done

source /opt/ros/humble/setup.bash
if [[ -f install/setup.bash ]]; then
  source install/setup.bash
fi
export ROS_DOMAIN_ID="${ROS_DOMAIN_ID:-14}"
export ROS_LOCALHOST_ONLY="${ROS_LOCALHOST_ONLY:-0}"

echo "=== env ==="
echo "ROS_DOMAIN_ID=${ROS_DOMAIN_ID}"
echo "ROS_LOCALHOST_ONLY=${ROS_LOCALHOST_ONLY}"
echo

echo "=== nodes ==="
ros2 node list | sort | grep -E 'camera|robot_state|joint_state|rtabmap|rgbd' || true
echo

echo "=== camera info ==="
timeout 4 ros2 topic echo /camera/camera/color/camera_info --once --field width || true
timeout 4 ros2 topic echo /camera/camera/color/camera_info --once --field height || true
timeout 4 ros2 topic echo /camera/camera/aligned_depth_to_color/camera_info --once --field width || true
timeout 4 ros2 topic echo /camera/camera/aligned_depth_to_color/camera_info --once --field height || true
echo

echo "=== camera hz short ==="
timeout 6 ros2 topic hz /camera/camera/color/image_raw || true
timeout 6 ros2 topic hz /camera/camera/aligned_depth_to_color/image_raw || true
echo

echo "=== tf smoke ==="
timeout 5 ros2 run tf2_ros tf2_echo base_footprint camera_color_optical_frame || true
timeout 5 ros2 run tf2_ros tf2_echo map base_footprint || true
echo

echo "=== rtabmap once ==="
timeout 8 ros2 topic echo /rtabmap/odom_info --once | grep -E 'lost|matches|inliers|features|local_map_size' || true
timeout 8 ros2 topic echo /rtabmap/map --once --field info || true
echo

echo "=== live watch (${watch_seconds}s) ==="
python3 - <<PY
import math
import subprocess
import time

deadline = time.time() + float("${watch_seconds}")

def run(cmd, timeout=2.0):
    try:
        return subprocess.check_output(cmd, text=True, stderr=subprocess.DEVNULL, timeout=timeout)
    except Exception:
        return ""

last_pose = None
while time.time() < deadline:
    info = run(["ros2", "topic", "echo", "/rtabmap/odom_info", "--once"], 2.5)
    if info:
        vals = {}
        for line in info.splitlines():
            if ":" in line:
                key, value = line.split(":", 1)
                vals[key.strip()] = value.strip()
        print(
            "/rtabmap/odom_info:"
            f" lost={vals.get('lost')}"
            f" matches={vals.get('matches')}"
            f" inliers={vals.get('inliers')}"
            f" features={vals.get('features')}"
            f" local_map_size={vals.get('local_map_size')}"
        )

    tf = run(["ros2", "run", "tf2_ros", "tf2_echo", "map", "base_footprint"], 2.5)
    trans = None
    yaw = None
    for line in tf.splitlines():
        if "Translation:" in line:
            nums = line.split("[", 1)[1].split("]", 1)[0].split(",")
            trans = tuple(float(n) for n in nums)
        if "Rotation: in RPY (degree)" in line:
            nums = line.split("[", 1)[1].split("]", 1)[0].split(",")
            yaw = float(nums[2])
    if trans and yaw is not None:
        if last_pose is None:
            print(f"tf map->base_footprint: x={trans[0]:.3f} y={trans[1]:.3f} yaw={yaw:.1f}deg")
        else:
            dx = trans[0] - last_pose[0]
            dy = trans[1] - last_pose[1]
            dyaw = yaw - last_pose[2]
            while dyaw > 180:
                dyaw -= 360
            while dyaw < -180:
                dyaw += 360
            print(
                f"tf map->base_footprint: x={trans[0]:.3f} y={trans[1]:.3f}"
                f" yaw={yaw:.1f}deg delta={math.hypot(dx, dy):.3f}m/{dyaw:.1f}deg"
            )
        last_pose = (trans[0], trans[1], yaw)

    time.sleep(1.0)
PY

echo
echo "=== pass criteria ==="
echo "- camera: color/depth both near 15 Hz at 424x240"
echo "- rtabmap: lost=false, inliers preferably > 100 while moving slowly"
echo "- tf: map -> base_footprint exists and changes when the robot moves"
