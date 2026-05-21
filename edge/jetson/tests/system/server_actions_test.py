import asyncio
from types import SimpleNamespace

from jetson.apps.server_actions import (
    ActionCatalog,
    ActionMotion,
    ActionMotionFrame,
    ActionSound,
    RobotAction,
    RobotActionManager,
)
from jetson.libs.services.control.drive_service import DriveControlService


WEB_LIMITS = {
    "servos": {
        "head_x": {"min": 80.0, "max": 100.0, "home": 90.0},
        "head_y": {"min": 80.0, "max": 100.0, "home": 90.0},
        "front_left_x": {"min": 90.0, "max": 135.0, "home": 112.5},
        "front_left_y": {"min": 80.0, "max": 105.0, "home": 92.5},
        "front_right_x": {"min": 45.0, "max": 90.0, "home": 67.5},
        "front_right_y": {"min": 75.0, "max": 100.0, "home": 87.5},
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
                    for name in WEB_LIMITS["servos"]
                }
            )
        )
        self.servo_history = []

    def set_motor_speeds(self, left, right):
        pass

    def set_servo_angles(self, angles):
        self.servo_history.append(dict(angles))

    def stop_motors(self):
        pass

    def home_servos(self):
        pass


class FakeSpeaker:
    def __init__(self):
        self.calls = []

    def play_action(self, action_name, *, warmup=True):
        self.calls.append((action_name, warmup))
        return SimpleNamespace(
            ok=True,
            payload={"status": "ok", "last_played_action": action_name},
        )


class FakeSwim:
    def __init__(self):
        self.stop_count = 0

    def stop_swim(self):
        self.stop_count += 1
        return True

    async def wait_stopped(self, timeout=1.0):
        return None


def make_manager():
    action = RobotAction(
        name="discovery",
        label="발견",
        sound=ActionSound(action=None, warmup=False),
        motion=ActionMotion(
            frames=(
                ActionMotionFrame(
                    duration_s=0.0,
                    hold_s=0.0,
                    angles={"head_x": 200.0, "front_left_x": 130.0},
                ),
            ),
            stop_swim=True,
            home_on_exit=False,
            update_hz=60.0,
        ),
    )
    controller = FakeController()
    service = DriveControlService(controller)
    speaker = FakeSpeaker()
    swim = FakeSwim()
    manager = RobotActionManager(
        service,
        speaker,
        swim,
        catalog=ActionCatalog({"discovery": action}),
    )
    return manager, controller, speaker, swim


def test_action_manager_runs_sound_and_clamped_motion():
    async def run_once():
        manager, controller, speaker, swim = make_manager()

        payload = await manager.start_action("discovery", web_limits=WEB_LIMITS)
        assert payload["status"] == "running"
        await manager._task

        assert speaker.calls == []
        assert swim.stop_count == 1
        assert controller.servo_history
        assert controller.servo_history[-1]["head_x"] == 100.0
        assert controller.servo_history[-1]["front_left_x"] == 130.0
        assert manager.status_payload()["last_result"]["status"] == "ok"

    asyncio.run(run_once())


def test_action_catalog_payload_includes_sound_action():
    action = RobotAction(
        name="discovery",
        label="발견",
        sound=ActionSound(action="discovery", warmup=False),
        motion=ActionMotion(frames=(), stop_swim=True, home_on_exit=False),
    )
    payload = ActionCatalog({"discovery": action}).action_payload()

    assert payload["discovery"]["sound"] == {
        "action": "discovery",
        "warmup": False,
    }
