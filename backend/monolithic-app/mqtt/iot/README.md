# IoT MQTT 수동 테스트

backend 가 운영 broker 와 연동되었을 때 4 토픽 publish 를 수동으로 검증하기 위한 sample 모음.
운영용 EMQX 5.6.x 또는 로컬 mosquitto 둘 다 동일하게 사용한다.

## 토픽 contract (4-tier)

```
turtle/{deviceId}/{purpose}/{direction}
```

| purpose | direction | QoS | 설명 |
|---------|-----------|-----|------|
| sensor  | in        | 1   | 디바이스 → 서버, 쓰레기 검출 |
| pose    | in        | 0   | 디바이스 → 서버, 로봇 위치 (손실 허용) |
| status  | in        | 1   | 디바이스 → 서버, 로봇 상태 |
| ack     | in        | 1   | 디바이스 → 서버, 명령 완료 ACK |

`/in` suffix 는 echo loop 차단용. 서버 → 디바이스 토픽은 `/out` 을 사용한다.

## 사전 준비

### 1. broker 기동

옵션 A — 본 모듈의 통합 테스트용 mosquitto 재사용:
```bash
cd backend/monolithic-app/src/test/resources
docker compose -f docker-compose.iot-test.yml up -d
```

옵션 B — 운영 EMQX 사용: INFRA 팀의 broker URI / credential 적용

### 2. backend 기동

```bash
cd backend/monolithic-app
IOT_MQTT_BROKER_URI=tcp://localhost:1883 \
IOT_MQTT_USERNAME=iot-server \
IOT_MQTT_PASSWORD=iot-server-secret \
SPRING_PROFILES_ACTIVE=dev \
./gradlew bootRun
```

### 3. mosquitto-clients 설치 (publisher)

```bash
# Windows
winget install EclipseFoundation.Mosquitto

# macOS
brew install mosquitto

# Ubuntu
sudo apt install mosquitto-clients
```

또는 GUI 도구 (`MQTT Explorer` / `MQTTX` / IntelliJ MQTT plugin / Postman v10+) 로 동일 publish 가능.

## 실행

각 `*.sh` 파일은 `payloads/*.json` 을 broker 에 publish 한다. `MQTT_HOST`, `MQTT_PORT`, `MQTT_USER`, `MQTT_PASSWORD`, `DEVICE_ID` 환경변수를 override 할 수 있다.

```bash
# 토픽별 publish (default 환경)
./sensor.sh
./pose.sh
./status.sh
./ack.sh

# 디바이스 / broker override
DEVICE_ID=turtle-002 MQTT_HOST=emqx.prod.example.com ./sensor.sh

# 4 토픽 일괄
./publish-all.sh
```

## 결과 확인

### PostgreSQL

```bash
psql -h localhost -p 5432 -U echoturtle -d echoturtle <<'SQL'
SELECT trash_id, device_id, class_name, observed_at, received_at
FROM trash_detection
ORDER BY received_at DESC LIMIT 5;

SELECT device_id, status, status_ordered_at
FROM robot_status
ORDER BY status_ordered_at DESC LIMIT 5;

SELECT command_id, device_id, result
FROM robot_command_ack
ORDER BY received_at DESC LIMIT 5;

SELECT device_id, x, y, observed_at
FROM robot_position
ORDER BY received_at DESC LIMIT 5;
SQL
```

### MongoDB Time Series

```bash
mongosh mongodb://localhost:27017/echoturtle_chat <<'JS'
db.iot_event_raw.find().sort({observed_at: -1}).limit(8).pretty()
JS
```

## payload schema

각 토픽의 정확한 payload 필드는 `payloads/*.json` 을 참고한다. 내부 schema 는 다음 DTO 와 1:1 매핑:

- `sensor` → `kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload`
- `pose`   → `kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload`
- `status` → `kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload`
- `ack`    → `kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload`

### sensor class contract

`sensor` payload 는 `class_id` 를 기준으로 쓰레기 분류를 전달한다. `class_name` 은 전환 기간에만 선택적으로 허용하며, backend 는 `class_id` 로 canonical name 을 확정해 저장한다.

| class_id | canonical class_name |
|---------:|----------------------|
| 0 | `cigarette` |
| 1 | `bottle_cap` |
| 2 | `plastic_bag` |
| 3 | `paper` |
| 4 | `plastic_bottle` |
| 5 | `can` |
| 6 | `plastic_container` |
| 7 | `styrofoam` |
| 8 | `glass_bottle` |

`class_name` 을 함께 보낼 경우 `class_id` mapping 과 다르면 validation failure 로 거부된다. sample payload 는 snake_case 를 사용해야 하며, DTO 에 없는 필드는 포함하지 않는다.

## 참고

- 토픽 wildcard 구독 모니터링: `mosquitto_sub -h localhost -p 1883 -u iot-server -P iot-server-secret -t 'turtle/+/+/in' -v`
- 동일 시나리오의 자동화 검증: `./gradlew :test --tests "kr.echoturtle.monolithicapp.iot.*IT"` (HiveMQ Testcontainer)
