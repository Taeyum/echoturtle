# mqtt-bridge-service

MQTT broker (EMQX) 와 Kafka 사이의 양방향 이벤트 bridge 서비스.

## local profile Eureka 검증

- [ ] http://localhost:8761 에 mqtt-bridge-service 등록됨
- [ ] Gateway 경유 호출 (actuator/health) 200 OK

## 역할

- **업링크 (MQTT → Kafka)**: 로봇이 EMQX 에 발행한 상태/텔레메트리 메시지를 CloudEvents 1.0 envelope 으로 래핑하여 Kafka 토픽으로 발행한다.
- **다운링크 (Kafka → MQTT)**: `turtle.robot.command.v1` Kafka 토픽에서 명령 이벤트를 consume 하여 MQTT `robot/{robotId}/command` 토픽으로 발행한다.

## 구독 토픽

| MQTT 토픽 | Kafka 토픽 | 방향 |
|---|---|---|
| `robot/+/status` | `turtle.robot.status.v1` | 업링크 |
| `robot/+/telemetry` | `turtle.robot.telemetry.v1` | 업링크 |
| `robot/+/command` | `turtle.robot.command.v1` | 다운링크 |

## 기동

```bash
./gradlew :services:mqtt-bridge-service:bootRun --args='--spring.profiles.active=local'
```

## prod profile 완료 기준

- [ ] Eureka 없이 K8s Service DNS endpoint 사용
- [ ] `application-prod.yml` bind test: datasource/kafka/redis/env var 누락 시 fail-fast
- [ ] readiness/liveness/startup probe 경로: `/actuator/health/readiness`, `/actuator/health/liveness`
