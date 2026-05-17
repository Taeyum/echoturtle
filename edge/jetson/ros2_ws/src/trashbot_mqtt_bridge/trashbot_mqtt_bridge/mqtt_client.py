"""Small MQTT client wrapper for Jetson -> backend communication."""

from __future__ import annotations

import json
import os
import ssl
from dataclasses import dataclass
from typing import Any, Callable, Dict, Optional


@dataclass(frozen=True)
class MqttSettings:
    host: str = "echoturtle.kr"
    port: int = 8883
    use_tls: bool = True
    username: str = "iot-server"
    password: str = ""
    client_id: str = "jetson-turtle_small_001"
    keepalive: int = 60
    qos: int = 1

    @classmethod
    def from_env(cls, robot_id: str) -> "MqttSettings":
        return cls(
            host=os.getenv("MQTT_HOST", "echoturtle.kr"),
            port=int(os.getenv("MQTT_PORT", "8883")),
            use_tls=os.getenv("MQTT_USE_TLS", "true").lower() == "true",
            username=os.getenv("MQTT_USERNAME", "iot-server"),
            password=os.getenv("IOT_MQTT_PASSWORD", ""),
            client_id=os.getenv("MQTT_CLIENT_ID", f"jetson-{robot_id}"),
            keepalive=int(os.getenv("MQTT_KEEPALIVE", "60")),
            qos=int(os.getenv("MQTT_QOS", "1")),
        )


class EchoTurtleMqttClient:
    """Paho MQTT wrapper with the project defaults baked in."""

    def __init__(self, settings: MqttSettings) -> None:
        self.settings = settings
        self._client = self._build_client()
        self._connected = False

    @property
    def connected(self) -> bool:
        return self._connected

    def connect(self) -> None:
        self._client.connect(
            self.settings.host,
            self.settings.port,
            keepalive=self.settings.keepalive,
        )
        self._client.loop_start()

    def disconnect(self) -> None:
        self._client.loop_stop()
        self._client.disconnect()
        self._connected = False

    def publish_json(
        self,
        topic: str,
        payload: Dict[str, Any],
        qos: Optional[int] = None,
    ) -> int:
        msg = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
        result = self._client.publish(
            topic,
            msg,
            qos=self.settings.qos if qos is None else qos,
            retain=False,
        )
        return int(result.mid)

    def subscribe(self, topic: str, qos: Optional[int] = None) -> None:
        self._client.subscribe(
            topic,
            qos=self.settings.qos if qos is None else qos,
        )

    def set_message_callback(self, callback: Callable[..., None]) -> None:
        self._client.on_message = callback

    def _build_client(self):
        try:
            import paho.mqtt.client as mqtt
        except ImportError as exc:
            raise RuntimeError(
                "paho-mqtt is required. Install it with `pip3 install paho-mqtt`."
            ) from exc

        client = self._make_paho_client(mqtt)
        if self.settings.username and self.settings.password:
            client.username_pw_set(
                self.settings.username, self.settings.password
            )
        elif self.settings.username:
            client.username_pw_set(self.settings.username)

        if self.settings.use_tls:
            client.tls_set(tls_version=ssl.PROTOCOL_TLSv1_2)

        client.reconnect_delay_set(min_delay=1, max_delay=120)
        client.on_connect = self._on_connect
        client.on_disconnect = self._on_disconnect
        return client

    def _make_paho_client(self, mqtt):
        try:
            return mqtt.Client(
                callback_api_version=mqtt.CallbackAPIVersion.VERSION2,
                client_id=self.settings.client_id,
                protocol=mqtt.MQTTv5,
            )
        except AttributeError:
            return mqtt.Client(
                client_id=self.settings.client_id,
                protocol=mqtt.MQTTv311,
            )

    def _on_connect(self, _client, _userdata, _flags, reason_code, *_args):
        self._connected = int(reason_code) == 0

    def _on_disconnect(self, _client, _userdata, *_args):
        self._connected = False
