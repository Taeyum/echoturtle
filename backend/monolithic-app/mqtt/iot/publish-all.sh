#!/usr/bin/env bash
# IoT MQTT — 4 토픽 일괄 publish (수동 회귀 검증용)
# 사용: ./publish-all.sh
set -euo pipefail

SCRIPT_DIR="$( cd "$( dirname "${BASH_SOURCE[0]}" )" && pwd )"

"${SCRIPT_DIR}/sensor.sh"
"${SCRIPT_DIR}/status.sh"
"${SCRIPT_DIR}/ack.sh"
"${SCRIPT_DIR}/pose.sh"

echo
echo "전체 4 토픽 publish 완료. 결과는 README.md 의 '결과 확인' 절차로 확인한다."
