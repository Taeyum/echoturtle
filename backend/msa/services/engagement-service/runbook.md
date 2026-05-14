# engagement-service Cutover Runbook

> 본 runbook 은 `migration-runbook-template.md` (2026-05-07 baseline) 를 engagement-service 에 인스턴스화한 결과물이다. Phase 1 strangler 마이그레이션의 cutover / rollback 절차와 의사결정 기록을 담는다.

## Status

Draft (Phase 1 implementation 진행 중) — Stage 1 (Shadow) 진입 시점에 Approved 로 갱신.

## 1. 사전 조건 체크리스트

cutover 진입 전 모두 충족되어야 한다.

- [ ] `api-inventory.yaml` 의 engagement-service endpoint 가 모두 `implemented` (Raid / Participation / TurtleStats / Badge / RaidRecord / RaidTrashSummary)
- [ ] `events/registry.yaml` 의 engagement publisher / consumer event 가 모두 implemented:
  - publisher: `turtle.raid.completed.v1`, `turtle.raid.cancelled.v1`, `turtle.participation.verified.v1`, `turtle.points.earned.v1`, `turtle.badge.awarded.v1`
  - consumer: `turtle.collection.recorded.v1` (raid_trash_summary projection), `turtle.photo.confirmed.v1` (RaidPhotoPermissionPort projection)
- [ ] Flyway V001 ~ V004 적용 완료 (engagement schema + raid_trash_summary 포함)
- [ ] `/internal/photo-permission` HMAC 인증 negative test 6 종 통과
- [ ] CloudEvents `ce_source` consumer-side 검증 통과 (ArchUnit Rule 6 — `KAFKA_CONSUMER_MUST_VERIFY_CE_SOURCE`)
- [ ] outbox + PollingOutboxRelay 동작 확인 (`engagement.outbox` row insert → publish counter 증가)
- [ ] Gateway route 등록 — `/api/v1/raids/**`, `/api/v1/raid-records/**`, `/api/v1/participations/**`, `/api/v1/badges/**`, `/api/v1/turtle-stats/**` → `engagement-service`
- [ ] RPO / RTO 확정 (§6)
- [ ] endpoint × writeMode 분류 완료 (§2.1)
- [ ] Negative test 통과 (§8)

## 2. writeMode 5 종 결정

본 service 의 모든 endpoint 는 `none` / `freeze_then_cutover` / `backfill_replay_cutover` / `monolith_only_until_full_cutover` 중 하나의 writeMode 를 가진다. **`dual_write` 는 금지 (BANNED)**.

### 2.1 endpoint × writeMode 분류

| endpoint | method | writeMode | 근거 |
|---|---|---|---|
| `/api/v1/raids/{raidId}` | `GET` | `none` | read-only |
| `/api/v1/raids/official` | `GET` | `none` | read-only |
| `/api/v1/raids/citizen/**` | `GET` | `none` | read-only |
| `/api/v1/raids/my` | `GET` | `none` | read-only |
| `/api/v1/raids/citizen` | `POST` | `backfill_replay_cutover` | citizen raid 생성. outbox + idempotent consumer 확보, 무다운타임 |
| `/api/v1/raids/official` | `POST` | `freeze_then_cutover` | ADMIN 전용 official raid 생성. write QPS 매우 낮음 (분당 < 1), 5 분 freeze 허용 |
| `/api/v1/raids/citizen/{raidId}` | `PATCH` | `backfill_replay_cutover` | 시민 raid 수정 |
| `/api/v1/raids/{raidId}` | `DELETE` | `freeze_then_cutover` | 본인 raid 삭제, 쓰기 QPS 매우 낮음 |
| `/api/v1/raids/{raidId}/start` | `POST` | `freeze_then_cutover` | lifecycle 전이. shadow 단계에서 race 확인 후 freeze |
| `/api/v1/raids/{raidId}/complete` | `POST` | `freeze_then_cutover` | lifecycle 종료. 종료 이벤트 발행 의존 |
| `/api/v1/raids/{raidId}/participations` | `POST` | `backfill_replay_cutover` | 참여 신청. event-sourced 가능 |
| `/api/v1/raids/{raidId}/participations/verify` | `POST` | `freeze_then_cutover` | QR 검증. token TTL 10초라 일시 freeze 영향 미미 |
| `/api/v1/raids/{raidId}/participations/complete-all` | `POST` | `freeze_then_cutover` | ADMIN/HOST 자동 완료 |
| `/api/v1/raids/{raidId}/participations/{participationId}` | `DELETE` | `freeze_then_cutover` | 참여 취소 |
| `/api/v1/participations/my` | `GET` | `none` | read-only |
| `/api/v1/turtle-stats/**` | `GET` | `none` | read-only |
| `/api/v1/badges/**` | `GET` | `none` | read-only |
| `/api/v1/raid-records/**` | `GET` | `none` | read-only |
| `/api/v1/raids/{raidId}/trash-summary` | `GET` | `monolith_only_until_full_cutover` | Phase 1 동안 robot-collection-service 가 `turtle.collection.recorded.v1` 발행 → 양쪽 projection 갱신. MSA 측은 read API 제공만 |

## 3. Cutover 단계

### Stage 1: Shadow Traffic

- Gateway 가 외부 요청을 monolith + engagement-service 양쪽으로 mirror. monolith 응답만 client 에 반환
- 비교 metric:
  - response body diff rate (JSON normalized, timestamps/UUID mask)
  - p99 latency 차이
  - 5xx rate
- **통과 기준**:
  - response diff rate < 0.1% (1000 req 당 1 건 미만)
  - MSA 5xx rate < monolith 5xx rate × 1.5
  - 최소 24h 관찰
- 미통과 시 root cause 분석 (가장 흔한 원인: `RaidPhotoPermissionPort` projection lag, ce_source mismatch, 시간대 직렬화 차이)

### Stage 2: Canary

- traffic ratio: **1% → 5% → 25% → 50% → 100%**
- 각 단계 최소 30 분 관찰
- **통과 기준**:
  - error rate < 0.5%
  - p99 latency < monolith p99 + 50ms
  - monolith vs MSA response code 분포 차이 < 1%p
- 회귀 시 즉시 0% rollback

### Stage 3: Full Cutover

- gateway route 100% engagement-service
- monolith 의 engagement 도메인 write endpoint → `410 Gone`, read endpoint → `read-only` (writeMode = `monolith_only_until_full_cutover` 였던 trash-summary 는 단계적으로 `410` 으로 폐기)

### Stage 4: Decommission Gate

- [ ] 100% MSA 운영 후 7 일 이상 회귀 없음
- [ ] `engagement.outbox` 잔여 row 0 건
- [ ] monolith `engagement.*` 테이블 신규 write 없음 (audit log)

## 4. Rollback 절차

1. Gateway route 즉시 0% MSA → 100% monolith
2. `backfill_replay_cutover` writeMode 의 outbox 미발행 row stop & flush (PollingOutboxRelay graceful shutdown — in-flight batch 완료까지 대기, max 30s). 실패 row 는 dead-letter audit table 로 이동
3. `freeze_then_cutover` writeMode 의 monolith write freeze 해제
4. Stage 1 (Shadow) 로 회귀 → root cause 분석 → patch 후 재진입
5. Rollback incident report (회복 시점 / 영향 범위 / root cause / 재발 방지) 작성

## 5. Data Parity 검증

- **Stage 1 (shadow)**: 응답 JSON diff rate (timestamp / UUID 등 비결정 필드 mask 후)
- **cutover 직후**: monolith `engagement.*` vs MSA `engagement.*` row count + max(updated_at) 비교
- **Kafka projection parity**:
  - `turtle.collection.recorded.v1` producer count = consumer processed_events count (engagement-service)
  - `turtle.photo.confirmed.v1` producer count = engagement-service `raid_photo_permission` consumer count
  - lag > 0 이면 cutover 보류
- **raid_trash_summary parity** (Epic 08):
  ```sql
  -- monolith (모놀리식 engagement.raid_trash_summary)
  SELECT raid_id, trash_type, count FROM engagement.raid_trash_summary ORDER BY 1,2;
  -- MSA
  SELECT raid_id, trash_type, count FROM engagement.raid_trash_summary ORDER BY 1,2;
  ```
  두 결과의 `(raid_id, trash_type, count)` 튜플 집합이 일치하면 parity 달성.

## 6. RPO / RTO

- **RPO**: 5 초 — outbox poll 주기 (3 초) + Kafka producer ack 시간 (~1초) + safety margin
- **RTO**: 10 분 — Gateway route switch + JVM warm-up + Eureka deregistration propagation
- monolithic-app 의 SLO 와 cross-check: monolithic 의 raid 도메인 RPO/RTO 와 동일하거나 더 엄격해야 함

## 7. 관측 (Metrics + Logs)

- **이벤트 발행/소비**:
  - `engagement.outbox_publish_attempt_total{event_type}`
  - `engagement.outbox_publish_failure_total{event_type}`
  - `engagement.raid_trash_summary.projection.failure.count{trashType}` (Epic 08 추가)
  - `engagement.kafka_consumer_lag{topic, group_id}`
- **internal auth**: `engagement.internal_auth_failure_total{reason}` (HMAC missing / invalid timestamp / replay / wrong signature)
- **shadow diff**: `engagement.shadow_response_diff_total{endpoint}` (gateway 측 metric)
- **canary ratio**: `engagement.canary_traffic_ratio_gauge` (gateway 측 metric)
- **DB connection pool**: `hikaricp_connections_{active, idle, pending}`
- 상세 metric 정의는 `metrics-catalog.yaml` 참조

## 8. Negative Test (cutover 전 필수 통과)

- [ ] `/internal/photo-permission` 인증 실패 6 종 (HMAC missing / invalid timestamp / replay / wrong signature / wrong principal / expired token) → 401/403
- [ ] PollingOutboxRelay reboot 후 미발행 row 재시도 (graceful kill -9 후 재기동 → unpublished row N 번 안에 발행)
- [ ] Gateway 의 외부 요청 `X-Internal-*` 헤더 strip 확인 (header smuggling 방지)
- [ ] `freeze_then_cutover` endpoint freeze flag 가 monolith side 에서 정확히 enforce
- [ ] `turtle.collection.recorded.v1` 같은 dedup_key 두 번 받아도 한 번만 UPSERT (idempotent — Epic 08 raid_trash_summary 의 `ON CONFLICT DO UPDATE`)
- [ ] CloudEvents `ce_source` 가 예상 publisher (`/turtle/robot-collection-service`) 와 다른 경우 consumer reject (Epic 08 `RobotCollectionDetectedConsumer` 가 skip + ack)

## 9. 책임자

- **migration owner**: engagement domain team lead — cutover 진행/보류 판단
- **on-call**: SRE on-call team — Stage 1~3 모니터링 + rollback 트리거
- **approval**: project owner — Stage 3 (Full Cutover) 진입 승인 + Stage 4 decommission gate 승인
- **review**: 본 runbook 의 작성/수정에 대한 review 는 별도 review 단계에서 수행

## 10. References

- `migration-runbook-template.md` (baseline template)
- `api-inventory.yaml` — endpoint × writeMode SoT
- `events/registry.yaml` — Kafka topic / publisher / consumer
- `schema-ownership.md` — engagement schema / backfill source
- `adr-internal-auth.md` — `/internal/**` HMAC 표준
- ADR-977 (`02_architecture/977_adr_heatmap_cross_service_design.md`) — Projection-Kafka cross-service 표준
- `metrics-catalog.yaml` — Prometheus metric 정의
- `.claude/rules/transaction-management.md` — TX/connection pool 정책
