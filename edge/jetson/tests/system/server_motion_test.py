import asyncio
from types import SimpleNamespace

import pytest

from jetson.apps.server_motion import REAR_SERVO_FIELDS, SwimMotionManager
from jetson.libs.services.control.drive_service import DriveControlService


WEB_LIMITS = {
    "servos": {
        "front_left_x": {"min": 90.0, "max": 135.0, "home": 135.0},
        "front_left_y": {"min": 80.0, "max": 105.0, "home": 90.0},
        "front_right_x": {"min": 45.0, "max": 90.0, "home": 45.0},
        "front_right_y": {"min": 75.0, "max": 100.0, "home": 90.0},
        "rear_left_x": {"min": 90.0, "max": 130.0, "home": 110.0},
        "rear_right_x": {"min": 50.0, "max": 90.0, "home": 70.0},
    }
}


class FakeController:
    def __init__(self):
        self.config = SimpleNamespace(
            servos=SimpleNamespace(
                servos={
                    name: SimpleNamespace(
                        min_angle=45.0,
                        max_angle=135.0,
                        home_angle=90.0,
                    )
                    for name in (
                        "head_x",
                        "head_y",
                        "front_left_x",
                        "front_left_y",
                        "front_right_x",
                        "front_right_y",
                        "rear_left_x",
                        "rear_right_x",
                    )
                }
            )
        )
        self.motor_speeds = None
        self.servo_angles = {}
        self.servo_history = []

    def set_motor_speeds(self, left, right):
        self.motor_speeds = (left, right)

    def set_servo_angles(self, angles):
        self.servo_angles = dict(angles)
        self.servo_history.append(dict(angles))

    def stop_motors(self):
        self.motor_speeds = (0.0, 0.0)

    def home_servos(self):
        self.servo_angles = {}


def make_manager():
    service = DriveControlService(FakeController())
    return SwimMotionManager(service)


def test_swim_uses_web_limit_midpoints_when_home_is_at_edge():
    manager = make_manager()
    centers = manager._centers_from_limits(WEB_LIMITS, "range-mid")
    x_amp = manager._default_shared_amplitude(
        ("front_left_x", "front_right_x"),
        centers,
        WEB_LIMITS,
    )
    y_amp = manager._default_shared_amplitude(
        ("front_left_y", "front_right_y"),
        centers,
        WEB_LIMITS,
    )
    rear_x_amp = manager._default_shared_amplitude(REAR_SERVO_FIELDS, centers, WEB_LIMITS)

    assert centers["front_left_x"] == 112.5
    assert centers["front_right_x"] == 67.5
    assert x_amp == 22.5

    start_angles = manager._swim_angles(
        centers,
        x_amp,
        y_amp,
        rear_x_amp,
        True,
        0.0,
        WEB_LIMITS,
    )
    stroke_angles = manager._swim_angles(
        centers,
        x_amp,
        y_amp,
        rear_x_amp,
        True,
        0.65,
        WEB_LIMITS,
    )

    assert start_angles["front_left_x"] == 135.0
    assert start_angles["front_right_x"] == 45.0
    assert start_angles["front_left_y"] == 96.25
    assert start_angles["front_right_y"] == 83.75
    assert stroke_angles["front_left_x"] == 90.0
    assert stroke_angles["front_right_x"] == 90.0

    for angles in (start_angles, stroke_angles):
        for field_name, angle in angles.items():
            limit = WEB_LIMITS["servos"][field_name]
            assert limit["min"] <= angle <= limit["max"]


def test_swim_clamps_servo_angles_to_web_limits():
    manager = make_manager()

    assert manager._clamp_servo_angle(180.0, "front_right_x", WEB_LIMITS) == 90.0
    assert manager._clamp_servo_angle(0.0, "front_right_x", WEB_LIMITS) == 45.0
    assert manager._clamp_servo_angle(180.0, "rear_left_x", WEB_LIMITS) == 130.0


def test_drive_linked_swim_uses_shared_absolute_wheel_speed_for_both_sides():
    manager = make_manager()
    manager.set_drive(0.5, -0.25)

    left_active, right_active = manager._advance_phases(
        dt=1.5,
        cycle_sec=3.0,
        drive_linked=True,
        linked_speed_scale=2.0,
    )

    assert left_active is True
    assert right_active is True
    assert manager._left_phase == pytest.approx(0.375, abs=0.001)
    assert manager._right_phase == pytest.approx(0.375, abs=0.001)


def test_drive_linked_swim_keeps_moving_during_in_place_turn():
    manager = make_manager()
    manager.set_drive(0.5, -0.5)

    left_active, right_active = manager._advance_phases(
        dt=1.5,
        cycle_sec=3.0,
        drive_linked=True,
        linked_speed_scale=2.0,
    )

    assert left_active is True
    assert right_active is True
    assert manager._left_phase == pytest.approx(0.5, abs=0.001)
    assert manager._right_phase == pytest.approx(0.5, abs=0.001)


def test_drive_linked_swim_centers_idle_side():
    manager = make_manager()
    centers = manager._centers_from_limits(WEB_LIMITS, "range-mid")
    x_amp = manager._default_shared_amplitude(
        ("front_left_x", "front_right_x"),
        centers,
        WEB_LIMITS,
    )
    y_amp = manager._default_shared_amplitude(
        ("front_left_y", "front_right_y"),
        centers,
        WEB_LIMITS,
    )
    rear_x_amp = manager._default_shared_amplitude(REAR_SERVO_FIELDS, centers, WEB_LIMITS)

    angles = manager._swim_angles_for_phases(
        centers,
        x_amp,
        y_amp,
        rear_x_amp,
        True,
        0.65,
        0.65,
        True,
        False,
        WEB_LIMITS,
    )

    assert angles["front_left_x"] == 90.0
    assert angles["front_right_x"] == centers["front_right_x"]
    assert angles["rear_right_x"] == centers["rear_right_x"]


def test_start_swim_applies_angles_without_task_failure():
    async def run_once():
        manager = make_manager()
        await manager.start_swim(
            cycle_sec=0.02,
            prepare_sec=0.0,
            update_hz=100.0,
            cycles=1.0,
            home_on_exit=False,
            web_limits=WEB_LIMITS,
        )

        loop = asyncio.get_running_loop()
        deadline = loop.time() + 0.5
        while manager.is_running() and loop.time() < deadline:
            await asyncio.sleep(0.01)

        manager.stop_swim()
        assert not manager.is_running()
        assert manager._service.controller.servo_history

    asyncio.run(run_once())
