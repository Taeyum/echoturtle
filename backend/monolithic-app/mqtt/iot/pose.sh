#!/usr/bin/env bash
# IoT MQTT — pose 토픽 publish (QoS 0, 손실 허용)
# 사용: ./pose.sh
set -euo pipefail

MQTT_HOST="${MQTT_HOST:-localhost}"
MQTT_PORT="${MQTT_PORT:-1883}"
MQTT_USER="${MQTT_USER:-iot-server}"
MQTT_PASSWORD="${MQTT_PASSWORD:-iot-server-secret}"
DEVICE_ID="${DEVICE_ID:-turtle-001}"

SCRIPT_DIR="$( cd "$( dirname "${BASH_SOURCE[0]}" )" && pwd )"
PAYLOAD_FILE="${SCRIPT_DIR}/payloads/pose.json"
TOPIC="turtle/${DEVICE_ID}/pose/in"

echo "publish ${TOPIC} (QoS 0) → broker ${MQTT_HOST}:${MQTT_PORT}"
mosquitto_pub \
  -h "${MQTT_HOST}" -p "${MQTT_PORT}" \
  -u "${MQTT_USER}" -P "${MQTT_PASSWORD}" \
  -t "${TOPIC}" -q 0 \
  -f "${PAYLOAD_FILE}"
echo "done"
