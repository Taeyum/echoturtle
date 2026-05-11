# Duri Nav2 Goal Smoke Test Evidence

## Conclusion

- `S14P31C205-1254` 기준 Duri Gazebo Nav2 goal 주행 smoke test를 통과했다.
- `/navigate_to_pose` goal은 `SUCCEEDED`로 종료됐다.
- Nav2가 `/cmd_vel`과 `/cmd_vel_nav`에 0이 아닌 속도 명령을 발행했다.
- `/odom` pose가 `x ~= 0.0`에서 `x ~= 0.404m`로 변해 Gazebo 이동이 확인됐다.

## Test Setup

```bash
ros2 launch trashbot_navigation duri_nav2_bringup.launch.py gui:=false verbose:=false
```

Sent goal:

```bash
ros2 action send_goal /navigate_to_pose nav2_msgs/action/NavigateToPose \
  "{pose: {header: {frame_id: 'map'}, pose: {position: {x: 0.6, y: 0.0, z: 0.0}, orientation: {w: 1.0}}}}" \
  --feedback
```

## Result Summary

| Check | Result |
| --- | --- |
| Action result | `Goal finished with status: SUCCEEDED` |
| Goal frame | `map` |
| Goal pose | `x=0.6`, `y=0.0`, `yaw=0.0` |
| Odom before | `x ~= 0.0`, `y ~= 0.0` |
| Odom after | `x ~= 0.404`, `y ~= -0.000013` |
| Command velocity | `/cmd_vel` and `/cmd_vel_nav` produced non-zero commands |
| Lifecycle after goal | Nav2 managed nodes stayed `active [3]` |

`xy_goal_tolerance` is `0.20m`, so the goal can succeed before the odom pose reaches exactly `x=0.6`.

## Evidence Files

| File | Purpose |
| --- | --- |
| `01_odom_before_goal.txt` | Odom sample before sending the Nav2 goal |
| `02_map_once.txt` | Loaded smoke-test map sample |
| `03_navigate_to_pose_goal_result.txt` | `/navigate_to_pose` action feedback and final result |
| `04_cmd_vel_during_goal.txt` | Robot command velocity during goal execution |
| `05_cmd_vel_nav_during_goal.txt` | Nav2 velocity command during goal execution |
| `06_odom_after_goal.txt` | Odom sample after goal execution |
| `07_topic_list_after_goal.txt` | Topic list after goal execution |
| `08_node_list_after_goal.txt` | Node list after goal execution |
| `09_lifecycle_states_after_goal.txt` | Lifecycle state after goal execution |
