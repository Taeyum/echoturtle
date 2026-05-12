# Mari Remote Teleop Smoke Test Evidence

## Summary

Mari Jetson and the laptop were connected on `ROS_DOMAIN_ID=14`.
The test verified the remote `/cmd_vel` control path and the encoder-based odometry chain:

```text
/cmd_vel
  -> cmd_vel_to_motor.py
  -> MDD10A motor driver
  -> encoder_ticks_publisher.py
  -> /motor/encoder_ticks
  -> encoder_ticks_to_wheel_odom.py
  -> /odom
  -> /tf: odom -> base_footprint
```

## Result

The final smoke test passed.

- `/motor/encoder_ticks` changed after remote `/cmd_vel` input.
- `/odom` reported non-zero pose after the low-speed motion test.
- `odom -> base_footprint` TF was broadcast after enabling `publish_tf:=true`.

## Files

| File | Purpose |
| --- | --- |
| `01_encoder_current.txt` | Initial encoder tick sample before final TF fix |
| `02_odom_current.txt` | Initial odometry sample before final TF fix |
| `03_tf_current.txt` | Note for pre-fix TF failure state |
| `04_encoder_after_forward.txt` | Encoder sample after forward command before TF fix |
| `05_odom_after_forward.txt` | Odometry sample after forward command before TF fix |
| `06_topic_list_after_forward.txt` | Topic list after forward command before TF fix |
| `07_node_list_after_forward.txt` | Node list after forward command before TF fix |
| `08_encoder_after_cmd_vel_tf_fix.txt` | Encoder sample after `/cmd_vel` with TF fix |
| `09_odom_after_cmd_vel_tf_fix.txt` | Odometry sample after `/cmd_vel` with TF fix |
| `10_tf_after_cmd_vel_tf_fix.txt` | Successful `odom -> base_footprint` TF evidence |
| `11_topic_list_after_cmd_vel_tf_fix.txt` | Topic list after final TF fix |
| `12_node_list_after_cmd_vel_tf_fix.txt` | Node list after final TF fix |

## Key Evidence

Final TF sample from `10_tf_after_cmd_vel_tf_fix.txt`:

```text
Translation: [-0.107, 0.011, 0.000]
Rotation RPY degree: [0.000, -0.000, 24.106]
```

This confirms that encoder odometry was converted into an `odom -> base_footprint`
transform after remote motion input.
