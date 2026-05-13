# chat-media-service

## 서비스 소개

사진 S3 presign · confirm · `trash_photos` 연계 및 채팅 메시지 도메인을 단독으로 소유하는 MSA 서비스다.

주요 책임:

- 사진 업로드용 S3 Presigned URL 발급
- 업로드 완료 confirm 처리 (`Photo.confirmed = true` 갱신)
- 업로드 confirm 시 `trash_photos` 연계 링크 생성 (record-detail 종류별 사진 endpoint hint)
- 사진 soft delete 및 storage cleanup 요청 이벤트 발행
- 사진 목록/확정 응답의 업로더 프로필 및 삭제 권한(`canDelete`) 계산
- 채팅 메시지 저장 및 조회 (cursor pagination)
- 사진 / 메시지 도메인 이벤트 발행 (`turtle.photo.confirmed.v1`, `turtle.photo.deleted.v1`, `turtle.photo.storage-delete-requested.v1`)

### 데이터 저장소 (architecture decision)

Phase 1 의 `chat_media` 저장소 결정에 따른다 — 본 서비스가 owner 인 자원을 다음 두 저장소로 분리해 운영한다.

| 저장소 | 위치 | 용도 |
|---|---|---|
| **MongoDB** | collection `photos` / `chat_messages` / `trash_photos` (default DB: `echoturtle_chat`) | Photo / ChatMessage 본체와 TrashPhoto link (`@Document` Aggregate). raidId 기준 compound index 로 cursor pagination 최적화 |
| **PostgreSQL** | schema `chat` | outbox / processed_events 등 cross-cutting infra table. 도메인 본체는 MongoDB 가 소유하고, 이벤트 발행과 consumer 멱등성만 PostgreSQL 로 관리 |

Phase 1 cutover 기간에는 monolithic-app 과 동일 MongoDB cluster / 동일 collection (`photos`, `chat_messages`, `trash_photos`) 을 공유한다. ownership 만 chat-media-service 로 이동하고, monolith 의 쓰기 중단 시점이 단독 운영 진입 지점이다.

---

## Backfill / Replay Plan

### Source Inventory

monolithic-app 의 chat-media 도메인은 **MongoDB collection** 으로 저장된다 (PostgreSQL 관계형 테이블이 아니다).

| Source Collection | 위치 | 매핑 클래스 |
|---|---|---|
| `photos` | monolithic-app MongoDB (DB: `echoturtle_chat`) | `monolithic-app/src/main/java/kr/echoturtle/monolithicapp/chatmedia/photo/domain/Photo.java` (`@Document(collection = "photos")`) |
| `chat_messages` | monolithic-app MongoDB (DB: `echoturtle_chat`) | `monolithic-app/src/main/java/kr/echoturtle/monolithicapp/chatmedia/domain/ChatMessage.java` (`@Document(collection = "chat_messages")`) |
| `trash_photos` | monolithic-app MongoDB (DB: `echoturtle_chat`) | `monolithic-app/src/main/java/kr/echoturtle/monolithicapp/chatmedia/photo/domain/TrashPhoto.java` (`@Document(collection = "trash_photos")`) |

monolith `Photo` 의 필드 contract:

```
id          String  (UUIDv7 문자열, _id 로 저장 — 시간순 정렬용)
raidId      UUID    (compound index 의 첫 키)
uploaderId  UUID
objectKey   String  (S3 / MinIO object key)
visibility  PhotoVisibility  (enum: PUBLIC | RAID_ONLY)
fileSize    long    (bytes)
contentType String  (MIME type)
uploadedAt  Instant
confirmed   boolean (presign 발급 직후 false, 업로드 완료 시 true)
```

compound index: `(raidId ASC, _id DESC)` — 레이드별 최신순 cursor pagination 최적화.

monolith `trash_photos` 의 필드 contract:

```
id                String  (UUIDv7 문자열, _id 로 저장 — 시간순 정렬용)
raidId            UUID
photoId           String  (photos._id reference)
trashType         TrashReportType enum string
collectionEventId UUID nullable
detectionId       UUID nullable
linkedAt          Instant
```

target `trash_photos` 는 기존 `(raidId ASC, trashType ASC, _id DESC)` 조회 index 에 더해
`(raidId ASC, photoId ASC)` unique index 를 보장한다. confirm 멱등성 및 다른 `trashType`
재확정 409 정책이 이 unique index 에 의존하므로, 기동 시 common-infra `MongoIndexInitializer`가
선언형 Mongo index 를 생성한다.

### Target Ownership

| Target Collection | DB | 소유 서비스 |
|---|---|---|
| `photos` | `echoturtle_chat` (Phase 1) → 추후 분리 가능 | chat-media-service |
| `chat_messages` | `echoturtle_chat` (Phase 1) → 추후 분리 가능 | chat-media-service |
| `trash_photos` | `echoturtle_chat` (Phase 1) → 추후 분리 가능 | chat-media-service |

`photos` / `chat_messages` collection 의 schema 와 index 는 monolith 와 동일하다.
`trash_photos` 는 monolith schema 를 유지하되 confirm 멱등성 보장을 위해 `(raidId, photoId)` unique index 를 추가한다.
MongoDB 측은 collection ownership 만 chat-media-service 로 이동한다.

### Transform Rule

| 항목 | 규칙 |
|---|---|
| 변환 방식 | **Document field 변환 없음** — 동일 collection 을 공유하며 ownership 만 chat-media-service 로 전환. 단, `trash_photos` 는 confirm 멱등성 보장을 위해 unique index 를 추가 |
| Phase 1 운영 | monolith 와 chat-media-service 가 동일 MongoDB cluster + 동일 collection 을 공유한다 (병행 운영). 양쪽 application 의 Mongo URI 와 `uuid-representation=standard` 설정이 동일하면 `_id` 단위 강한 정합성이 자연 보장된다 |
| Phase 2 운영 (cutover) | monolith 의 쓰기 중단 → chat-media-service 단독 소유. monolith 는 read-only 모드로 7~14일 병행 후 의존 제거 |
| idempotency_key | `_id` (UUIDv7 문자열) — `upsert(_id)` 가 idempotent. ON CONFLICT 동치 |
| 시간대 | `uploadedAt` 은 Instant (UTC) — Mongo BSON Date 로 직렬화. timezone 변환 없음 |

### Incremental Replay

Phase 1 병행 운영 기간에는 두 application 이 **같은 collection 에 쓰기** 하므로 별도 replay 가 필요 없다. 단일 cluster 가 진실의 단일 출처.

| 시나리오 | 처리 방법 |
|---|---|
| Phase 1 정상 (병행) | 양쪽 application 이 동일 Mongo URI 와 `uuid-representation=standard` 사용 → 즉시 일관성 |
| 별도 DB 로 분리하는 경우 (미래) | `mongodump` + `mongorestore` 또는 change stream replay |
| outbox / Kafka 이벤트 동기 | `turtle.photo.confirmed.v1`, `turtle.photo.deleted.v1`, `turtle.photo.storage-delete-requested.v1` 등 도메인 이벤트는 chat-media-service 가 발행하도록 cutover |

### Parity Query

monolith / chat-media-service 가 같은 collection 을 공유하는 동안은 단일 cluster 가 진실의 출처이므로 별도 parity 비교가 불필요. **별도 DB 분리** 시 다음 쿼리로 검증한다.

```javascript
// MongoDB shell
db.photos.aggregate([
  {
    $group: {
      _id: { day: { $dateToString: { date: "$uploadedAt", format: "%Y-%m-%d" } } },
      total: { $sum: 1 },
      confirmed: { $sum: { $cond: ["$confirmed", 1, 0] } }
    }
  },
  { $sort: { "_id.day": -1 } }
])
```

두 cluster 의 `(day, total, confirmed)` 튜플 집합이 동일하면 parity 통과.

### `trash_photos` Link 정책

record-detail 의 종류별 사진 endpoint (`/api/v1/raid-records/official/{raidId}/trash-photos`) 가 사용하는 `trash_photos` link 는 본 서비스가 소유하는 Mongo collection 으로 관리한다.

| 케이스 | 처리 정책 |
|---|---|
| confirmed photo + `trashType` snapshot 보유 | 자동 backfill 허용. idempotency_key = `(raidId, photoId)` 복합. 재실행 시 중복 link 생성 차단 |
| confirmed photo + `trashType` 미보유 (legacy) | **자동 backfill 금지**. 임의 `trashType` 매핑은 record-detail 데이터 의미를 오염시킨다. product decision 필요 케이스로 분류, 별도 quarantine collection (`photos_backfill_pending`) 에 적재 후 product 검수 |

### Rollback 영향

| 시나리오 | 영향 | 재실행 가능성 |
|---|---|---|
| Phase 1 병행 운영 중 chat-media-service 중단 | monolith 가 단독 owner 로 fallback. 데이터 손실 0 | 가능 — chat-media-service 재기동만 |
| Phase 2 cutover 후 chat-media-service 중단 | photo presign / confirm 기능 중단. 사용자 영향 큼 | monolith 측 chat-media 코드 재활성 필요 (비상 운영) |
| 별도 DB 로 분리 후 잘못된 cluster 운영 | 정합성 깨짐 가능 | mongodump 백업 / change stream replay 로 복구 |

### Test Data Source

| 항목 | 값 |
|---|---|
| test data source | `synthetic` |
| 생성 방법 | Testcontainers MongoDB + Mongo init script + seed |
| 검증 환경 | `@DataMongoTest` (도메인 layer) + `@SpringBootTest` (통합) |

---

## 구현 현황

!270, !280, !290, !299 반영으로 chat-media-service 의 Phase 1 핵심 기능은 다음 범위까지 dev 에 머지됐다.

- Gradle 모듈, MongoDB document, PostgreSQL outbox/processed_events schema
- 사진 presigned URL, confirm, list, DELETE soft delete API
- `trash_photos` link 생성과 `(raidId, photoId)` unique index 기반 confirm 멱등성
- `PhotoResponse` uploader profile / `canDelete` 필드
- `RaidPhotoPermissionPort` + projection primary + engagement internal HTTP fallback
- `turtle.photo.confirmed.v1`, `turtle.photo.deleted.v1`, `turtle.photo.storage-delete-requested.v1` outbox 발행
- `http/chat-media-service.http` 기반 local direct smoke

남은 작업은 Gateway/Eureka route smoke, cutover readiness/rollback runbook, Epic 10 contract diff/E2E 검증이다.
