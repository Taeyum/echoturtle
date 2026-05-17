# chat-media-service Cutover Runbook

> 본 runbook 은 `migration-runbook-template.md` (2026-05-07 baseline) 를 chat-media-service 에 인스턴스화한 결과물이다.

## Status

Draft (Phase 1 implementation 진행 중) — Stage 1 (Shadow) 진입 시점에 Approved 로 갱신.

## 1. 사전 조건 체크리스트

- [ ] `api-inventory.yaml` 의 chat-media-service endpoint 가 모두 `implemented` (`.../photos/{photoId}/binary` 는 별도 — §2.1 참조):
  - 메시지: POST `/api/v1/chat/messages`, GET `/api/v1/chat/raids/{raidId}/messages`
  - 사진: POST `.../photos/presigned`, POST `.../photos/{photoId}/confirm`, GET `.../photos`, DELETE `.../photos/{photoId}`
- [ ] **binary endpoint 후속 구현 gate** — GET `.../photos/{photoId}/binary` 가 `501 Not Implemented` 상태이므로 cutover 진입 전 presigned redirect 또는 stream 본체 구현 필요 (또는 endpoint 제거 결정)
- [ ] `events/registry.yaml` 의 chat-media publisher event:
  - `turtle.photo.confirmed.v1` (engagement-service RaidPhotoPermissionPort projection 의존)
  - `turtle.photo.deleted.v1` (engagement-service projection 갱신)
  - `turtle.photo.storage-delete-requested.v1` (S3 cleanup workflow)
- [ ] MongoDB index 적용 완료 — `photos` `(raidId ASC, _id DESC)`, `trash_photos` `(raidId ASC, photoId ASC)` unique
- [ ] PostgreSQL `chat` schema outbox / processed_events 적용 (Flyway V001~)
- [ ] CloudEvents `ce_source` consumer-side 검증 (현재 chat-media 는 publisher 만이지만 enforce 규칙 유지)
- [ ] outbox + PollingOutboxRelay 동작 확인 (`chat.outbox` row insert → publish counter 증가)
- [ ] `/internal/photo-permission` HMAC 인증 fallback 동작 확인 (engagement-service RaidPhotoPermissionPort 가 호출)
- [ ] Gateway route 등록 — `/api/v1/chat/**` → `chat-media-service`
- [ ] MongoDB Phase 1 병행 운영: monolith 와 동일 cluster + `uuid-representation=standard` 설정 일치
- [ ] RPO / RTO 확정 (§6)
- [ ] endpoint × writeMode 분류 완료 (§2.1)
- [ ] Negative test 통과 (§8)

## 2. writeMode 5 종 결정

`chat-media-service` 는 MongoDB 를 monolith 와 **동일 cluster + 동일 collection 공유** (Phase 1) 로 운영한다. 이는 `dual_write` 가 아니라 ownership 만 이동하는 형태로, `_id` (UUIDv7) 단위 강한 정합성이 자연 보장되는 한 안전하다. (별도 ADR 불필요 — 같은 cluster 가 단일 진실 출처)

### 2.1 endpoint × writeMode 분류

| endpoint | method | writeMode | 근거 |
|---|---|---|---|
| `/api/v1/chat/raids/{raidId}/messages` | `GET` | `none` | read-only |
| `/api/v1/chat/messages` | `POST` | `backfill_replay_cutover` | idempotency_key = `_id` (UUIDv7), Phase 1 양쪽 cluster 공유로 즉시 일관성 |
| `/api/v1/chat/raids/{raidId}/photos/presigned` | `POST` | `backfill_replay_cutover` | photo 본체 생성. `_id` idempotency 동일 |
| `.../photos/{photoId}/confirm` | `POST` | `backfill_replay_cutover` | `(raidId, photoId)` unique index 기반 멱등 confirm. 다른 `trashType` 재확정 시 409 |
| `.../photos` | `GET` | `none` | read-only |
| `.../photos/{photoId}` | `DELETE` | `backfill_replay_cutover` | soft delete + storage delete request event. `_id` 기반 멱등 |
| `.../photos/{photoId}/binary` | `GET` | `none` (미구현) | **현재 `501 Not Implemented` 반환** — presigned redirect 또는 stream 설계 보류. read-only 분류는 향후 구현 후 적용 |

## 3. Cutover 단계

### Stage 1: Shadow Traffic

- Gateway 가 mirror traffic 을 monolith + chat-media-service 양쪽 발송. monolith 응답만 client 에 반환
- MongoDB 공유 구조 특성상 **양쪽 write 가 자동 동기화** → diff 는 application 계층 응답 형식에서만 발생
- 비교 metric:
  - response body diff rate (timestamp / `_id` mask)
  - `photos` / `trash_photos` collection row count parity (5 분 주기)
  - `outbox` publish counter 동기성 (양쪽 동일 event 두 번 발행되지 않는지)
- **통과 기준**:
  - response diff rate < 0.1%
  - collection parity drift < 0.1%
  - outbox 중복 event 0 건 (양쪽 publish 중 한 쪽만 발행되어야 함 — Stage 1 부터 chat-media-service 가 publisher 단독)

### Stage 2: Canary

- HTTP traffic ratio: **1% → 5% → 25% → 50% → 100%**
- 각 단계 최소 30 분 관찰
- **통과 기준**:
  - error rate < 0.5%
  - p99 latency < monolith p99 + 50ms
  - presigned URL 발급 성공률 > 99.9%
  - confirm 멱등성 보장 (동일 `(raidId, photoId)` 두 번 호출 시 두 번째는 200 OK + no-op 또는 같은 결과)

### Stage 3: Full Cutover

- Gateway 100% chat-media-service
- monolith 의 chat-media 도메인 write/read endpoint → `410 Gone` 또는 read-only
- monolith 의 photo-related Kafka producer 비활성화 (이미 Stage 1 부터 chat-media-service 가 단독 publisher)

### Stage 4: Decommission Gate

- [ ] 100% MSA 운영 후 7 일 이상 회귀 없음
- [ ] `chat.outbox` 잔여 row 0 건
- [ ] monolith `chat_media` 도메인 신규 write 없음 (audit log)
- [ ] MongoDB cluster 분리 결정 (Phase 2) — chat-media-service 단독 cluster 로 이전 또는 공유 유지

## 4. Rollback 절차

1. Gateway route 즉시 0% MSA → 100% monolith
2. MongoDB 공유 cluster 라 데이터는 그대로 — application 만 monolith 측으로 복귀
3. outbox 미발행 row stop & flush (PollingOutboxRelay graceful shutdown)
4. monolith 측 Kafka producer 재활성화 (Stage 1 부터 chat-media-service 가 단독이었지만 rollback 시 임시 재활성)
5. Stage 1 (Shadow) 로 회귀 → root cause 분석 → patch 후 재진입
6. Rollback incident report 작성

## 5. Data Parity 검증

- **Stage 1 (shadow)**: 응답 JSON diff rate
- **cutover 직후 — Phase 1 (공유 cluster)**:
  ```javascript
  // MongoDB shell
  db.photos.aggregate([
    { $group: {
        _id: { day: { $dateToString: { date: "$uploadedAt", format: "%Y-%m-%d" } } },
        total: { $sum: 1 },
        confirmed: { $sum: { $cond: ["$confirmed", 1, 0] } }
    } },
    { $sort: { "_id.day": -1 } }
  ])
  ```
  동일 cluster 라 `(day, total, confirmed)` 가 100% 일치해야 함
- **Phase 2 분리 cluster (미래)**: `mongodump` + `mongorestore` 또는 change stream replay 검증
- **Kafka projection parity**:
  - `turtle.photo.confirmed.v1` producer count (chat-media-service) = consumer processed_events count (engagement-service RaidPhotoPermissionPort)
  - lag > 0 이면 cutover 보류
- **`trash_photos` link parity**: confirmed photo 와 `trashType` snapshot 보유 row 만 link 생성된 상태 — `(raidId, photoId)` unique index 가 양쪽에서 enforce 되는지

## 6. RPO / RTO

- **RPO**: 5 초 — outbox poll 주기 + Kafka producer ack 시간
- **RTO**: 10 분 — Gateway route switch + JVM warm-up + Eureka deregistration propagation
- MongoDB 공유 cluster 구조라 cluster 자체 RPO/RTO 는 별도 (Atlas / 자체 운영 mongo 의 SLO)

## 7. 관측 (Metrics + Logs)

- **이벤트 발행**:
  - `chatmedia.outbox_publish_attempt_total{event_type}`
  - `chatmedia.outbox_publish_failure_total{event_type}`
- **MongoDB**:
  - `chatmedia.mongo_query_duration_seconds{collection, operation}`
  - `chatmedia.photo_confirm_duplicate_count` (idempotent retry)
  - `chatmedia.trash_photo_link_create_total{trashType}`
- **internal auth**: `chatmedia.internal_auth_failure_total{reason}` (`/internal/photo-permission`)
- **S3 / MinIO**: `chatmedia.presigned_url_issued_total`, `chatmedia.s3_put_success_rate`
- **shadow diff / canary ratio**: gateway 측 metric (engagement runbook 과 동일)
- **DB connection pool** (PostgreSQL outbox): `hikaricp_connections_{active, idle, pending}`

## 8. Negative Test (cutover 전 필수 통과)

- [ ] `/internal/photo-permission` 인증 실패 6 종 → 401/403
- [ ] PollingOutboxRelay reboot 후 미발행 row 재시도
- [ ] Gateway 의 외부 `X-Internal-*` 헤더 strip
- [ ] confirm 멱등성 — 동일 `(raidId, photoId)` 두 번 호출 시 두 번째도 200 OK + 동일 결과 (idempotent), 다른 `trashType` 으로 재확정 시 409 `(raidId, photoId)` unique index 충돌 응답
- [ ] photo soft delete 후 storage-delete-requested event 발행되는지 (deleted_at 갱신 + outbox row insert)
- [ ] MongoDB `uuid-representation=standard` 양쪽 일치 확인 (불일치 시 `_id` 비교 실패)
- [ ] 시간대 직렬화 — `uploadedAt` 이 UTC Instant 로 직렬화되어 양쪽 동일한 BSON Date 로 저장되는지

## 9. 책임자

- **migration owner**: chat-media domain team lead
- **on-call**: SRE on-call team
- **approval**: project owner — Stage 3 / Stage 4 진입 승인 + Phase 2 cluster 분리 결정

## 10. References

- `migration-runbook-template.md` (baseline template)
- `api-inventory.yaml` — chat-media endpoint × writeMode SoT
- `events/registry.yaml` — `turtle.photo.confirmed.v1`, `turtle.photo.deleted.v1`, `turtle.photo.storage-delete-requested.v1`
- `schema-ownership.md` — MongoDB `echoturtle_chat` ownership 이동
- README.md (Backfill / Replay Plan + trash_photos Link 정책) — Phase 1 vs Phase 2 운영 모델
- ADR-977 — Projection-Kafka cross-service 표준 (RaidPhotoPermissionPort 와 동일 패턴)
- `.claude/rules/transaction-management.md`
