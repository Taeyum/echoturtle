# robot-collection-service Cutover Runbook

> 본 runbook 은 `migration-runbook-template.md` (2026-05-07 baseline) 를 robot-collection-service 에 인스턴스화한 결과물이다.

## Status

Draft (Phase 1 implementation 진행 중) — Stage 1 (Shadow) 진입 시점에 Approved 로 갱신.

## 1. 사전 조건 체크리스트

- [ ] `api-inventory.yaml` 의 robot-collection-service endpoint 가 모두 `implemented` (GET `/api/v1/collections/{id}`)
- [ ] `events/registry.yaml` 의 robot-collection publisher / consumer event:
  - consumer: `turtle.robot.trash.detected.v1` (robot-device-service 발행) — **현재 listener 본체 TODO (수거 이벤트 자동 생성 로직 미구현). cutover 진입 전 본 logic 구현 필수**
  - publisher: `turtle.collection.recorded.v1` (engagement-service raid_trash_summary projection 의존)
- [ ] Flyway V001 적용 완료 (`robot_collection.collection_events` 테이블 + GIST index)
- [ ] PostGIS extension 사전 설치 (`CREATE EXTENSION postgis`) — Flyway 외 인프라 부트스트랩 단계 책임
- [ ] CloudEvents `ce_source` consumer-side 검증 통과 (ArchUnit Rule 6)
- [ ] outbox + PollingOutboxRelay 동작 확인 (`robot_collection.outbox` row insert → publish counter 증가)
- [ ] Gateway route 등록 — `/api/v1/collections/**` → `robot-collection-service`
- [ ] RPO / RTO 확정 (§6)
- [ ] endpoint × writeMode 분류 완료 (§2.1)
- [ ] Negative test 통과 (§8)
- [ ] **Trash-detected consumer 구현 완료** — `CollectionEventService.recordRobotCollection` 호출 + source eventId 보존 (현재 신규 UUID 생성으로 변경 필요) + `ON CONFLICT (id) DO NOTHING` idempotency 적용

## 2. writeMode 5 종 결정

robot-collection-service 는 외부 HTTP write endpoint 를 노출하지 않는다 (Kafka consumer 경로로만 write 수신). 따라서 HTTP endpoint 는 모두 `none` 이고, Kafka consume 경로는 별도 backfill 전략을 가진다.

### 2.1 endpoint × writeMode 분류

| endpoint | method | writeMode | 근거 |
|---|---|---|---|
| `/api/v1/collections/{id}` | `GET` | `none` | read-only |

### 2.2 Kafka consume 경로 (write 발생 지점, 향후 구현 후 활성화)

| Kafka 흐름 | writeMode (목표) | 근거 |
|---|---|---|
| `turtle.robot.trash.detected.v1` consume → INSERT `collection_events` + outbox publish | `backfill_replay_cutover` | (목표 설계) idempotency_key = source event `eventId` (UUID). monolith 의 `robot_collection_event` row 와 동일 PK 보존 → 재실행 안전 (`ON CONFLICT (id) DO NOTHING`) |

**현재 구현 상태**: `RobotCollectionEventConsumer.onTrashDetected` 는 `ce_source` 검증 후 payload 만 log 출력 (TODO). `CollectionEventService.recordRobotCollection` 도 `this.uuidV7Generator.next()` 로 신규 UUID 생성 — source eventId 미보존. 본 runbook 의 idempotency 설계는 **cutover 진입 전 listener 본체 구현 시점에 적용**된다.

monolith → MSA 전환 시 monolith 측의 `robot_collection_event` historical row 를 batch backfill (1000 rows/TX, exponential backoff retry, idempotency_key = `id`) 한 뒤 incremental cursor (`created_at` asc, 5분 주기) 로 진입.

## 3. Cutover 단계

### Stage 1: Shadow Traffic

- Gateway 의 mirror 대상은 HTTP read endpoint 만 (GET `/api/v1/collections/{id}`)
- Kafka consume 경로는 Stage 1 에서 monolith 와 MSA **양쪽이 같은 topic 을 동시 consume** (consumer-group 분리). 단, MSA 측의 INSERT 결과는 별도 schema 라 monolith 데이터에 영향 없음
- 비교 metric:
  - GET response body diff rate
  - `collection_events` row count parity (5분 주기)
  - p99 latency 차이
- **통과 기준**:
  - response diff rate < 0.1%
  - row count parity drift < 0.5% (Kafka redelivery 허용 범위)
  - 최소 24h 관찰

### Stage 2: Canary

- HTTP traffic ratio: **1% → 5% → 25% → 50% → 100%**
- Kafka consume 측은 stage-independent — robot-collection-service consumer group 이 메인. monolith 의 동일 consumer 는 step-down 단계에서 disable
- **통과 기준**:
  - error rate < 0.5%
  - p99 latency < monolith p99 + 50ms
  - 동일 endpoint response code 분포 차이 < 1%p

### Stage 3: Full Cutover

- Gateway 100% MSA
- monolith 의 `robot-collection` consumer disable → MSA 단독 consume
- monolith `/api/v1/collections/**` endpoint → `410 Gone`

### Stage 4: Decommission Gate

- [ ] 100% MSA 운영 후 7 일 이상 회귀 없음
- [ ] `robot_collection.outbox` 잔여 row 0 건
- [ ] monolith `robot_collection_event` 테이블 신규 write 없음 (audit log)

## 4. Rollback 절차

1. Gateway route 즉시 0% MSA → 100% monolith (HTTP read 측)
2. Kafka: MSA consumer group offset 보존, monolith consumer 재활성화 (양쪽 동시 consume 으로 복귀)
3. outbox 미발행 row stop & flush (PollingOutboxRelay graceful shutdown)
4. Stage 1 (Shadow) 로 회귀 → root cause 분석 → patch 후 재진입
5. Rollback incident report 작성

## 5. Data Parity 검증

- **Stage 1 (shadow)**: GET response JSON diff rate
- **cutover 직후**: monolith vs MSA row count + max(created_at) 비교
- **Kafka projection parity** (의존 service 영향):
  - `turtle.collection.recorded.v1` producer count (robot-collection-service) = consumer processed_events count (engagement-service raid_trash_summary)
  - lag > 0 이면 cutover 보류
- **Daily aggregate parity** (README §"Data Parity Query" 참조):
  ```sql
  -- source (monolithic-app DB)
  SELECT DATE_TRUNC('day', collected_at), COUNT(*), SUM(count)
  FROM robot_collection_event GROUP BY 1 ORDER BY 1;
  -- target (MSA DB)
  SELECT DATE_TRUNC('day', collected_at), COUNT(*), SUM(count)
  FROM robot_collection.collection_events GROUP BY 1 ORDER BY 1;
  ```
  `(day, event_cnt, trash_total)` 튜플 집합이 일치하면 parity 달성.

## 6. RPO / RTO

- **RPO**: 5 초 — outbox poll 주기 + Kafka producer ack 시간
- **RTO**: 10 분 — Gateway route switch + Kafka consumer rebalance + JVM warm-up

## 7. 관측 (Metrics + Logs)

- **이벤트 발행/소비**:
  - `robotcollection.outbox_publish_attempt_total{event_type}`
  - `robotcollection.outbox_publish_failure_total{event_type}`
  - `robotcollection.kafka_consumer_lag{topic, group_id}`
  - `robotcollection.collection_event_insert_total{trash_type}`
- **shadow diff**: `robotcollection.shadow_response_diff_total{endpoint}` (gateway)
- **canary ratio**: `robotcollection.canary_traffic_ratio_gauge` (gateway)
- **DB connection pool**: `hikaricp_connections_{active, idle, pending}`
- **PostGIS query latency**: `robotcollection.heatmap_query_duration_seconds` (heatmap 재도입 시점에 활용)

## 8. Negative Test (cutover 전 필수 통과)

- [ ] PollingOutboxRelay reboot 후 미발행 row 재시도 (graceful kill -9 → 재기동 후 발행 확인)
- [ ] `turtle.robot.trash.detected.v1` 같은 dedup_key 두 번 받아도 한 번만 INSERT (idempotent consumer — `ON CONFLICT (id) DO NOTHING`) **— listener 본체 구현 후 검증**
- [ ] CloudEvents `ce_source` 가 예상 publisher (`/turtle/robot-device-service`) 와 다른 경우 consumer reject
- [ ] Gateway 의 외부 `X-Internal-*` 헤더 strip 확인
- [ ] `collection_events.location` 이 NULL 인 row 가 GIST index 동작에 영향 없는지 확인 (좌표 부재 row 자동 제외 동작 검증)

## 9. 책임자

- **migration owner**: robot domain team lead
- **on-call**: SRE on-call team
- **approval**: project owner — Stage 3 / Stage 4 진입 승인

## 10. References

- `migration-runbook-template.md` (baseline template)
- `api-inventory.yaml` — robot-collection endpoint × writeMode SoT
- `events/registry.yaml` — `turtle.robot.trash.detected.v1`, `turtle.collection.recorded.v1`
- `schema-ownership.md` — `robot_collection.collection_events` ownership
- README.md (Backfill / Replay Plan 섹션) — monolith `robot_collection_event` → MSA `collection_events` 변환 규칙
- ADR-977 — Projection-Kafka cross-service 표준 (heatmap 재도입 시 적용)
- `.claude/rules/transaction-management.md`
