import yaml

from jetson.apps.server_http import normalized_web_limits, save_web_limits, web_limits_payload
from jetson.libs.config import RobotConfig


def test_normalized_web_limits_clamps_and_fills_defaults():
    limits = normalized_web_limits(
        {
            "mirrorMode": False,
            "drive": {
                "maxForward": 2.0,
                "maxReverse": 0.0,
                "maxTurn": 0.75,
            },
            "servos": {
                "head_x": {
                    "min": 140,
                    "max": 40,
                    "home": 200,
                },
                "head_y": {
                    "min": 52,
                    "max": 127,
                    "home": 88,
                },
            },
        }
    )

    assert limits["mirrorMode"] is False
    assert limits["drive"] == {
        "maxForward": 1.0,
        "maxReverse": 0.1,
        "maxTurn": 0.75,
    }
    assert limits["servos"]["head_x"] == {
        "min": 40.0,
        "max": 140.0,
        "home": 140.0,
    }
    assert limits["servos"]["head_y"] == {
        "min": 50.0,
        "max": 125.0,
        "home": 90.0,
    }
    assert limits["servos"]["rear_right_x"] == {
        "min": 45.0,
        "max": 135.0,
        "home": 90.0,
    }


def test_save_web_limits_persists_under_control_web_limits(tmp_path):
    config_path = tmp_path / "robot.yaml"
    data = {
        "robot_id": "test_robot",
        "control": {
            "servo": {
                "invert_fields": ["front_left_y"],
            },
        },
    }
    config_path.write_text(yaml.safe_dump(data), encoding="utf-8")
    robot_config = RobotConfig(profile="test", path=config_path, data=data)

    save_web_limits(
        robot_config,
        {
            "limits": {
                "mirrorMode": False,
                "drive": {
                    "maxForward": 0.6,
                    "maxReverse": 0.4,
                    "maxTurn": 0.3,
                },
                "servos": {
                    "head_x": {
                        "min": 50,
                        "max": 120,
                        "home": 88,
                    },
                },
            }
        },
    )

    saved = yaml.safe_load(config_path.read_text(encoding="utf-8"))
    limits = saved["control"]["web"]["limits"]
    assert limits["mirrorMode"] is False
    assert limits["drive"] == {
        "maxForward": 0.6,
        "maxReverse": 0.4,
        "maxTurn": 0.3,
    }
    assert limits["servos"]["head_x"] == {
        "min": 50.0,
        "max": 120.0,
        "home": 90.0,
    }
    assert saved["control"]["servo"]["invert_fields"] == ["front_left_y"]

    payload = web_limits_payload(robot_config)
    assert payload["limits"]["servos"]["head_x"]["home"] == 90.0
