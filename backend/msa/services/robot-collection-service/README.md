# robot-collection-service

## 서비스 소개

IoT 로봇 자동 수거(`ROBOT_AUTO`) 이벤트를 단독으로 소유하는 MSA 서비스다.
`robot_collection` PostgreSQL 스키마를 소유하며 다음 책임을 가진다.

- 수거 이벤트(`collection_events`) 기록 및 조회
- 위치 기반 히트맵 타일 집계 (PostGIS GEOGRAPHY 인덱스 활용)
- Kafka outbox 패턴으로 수거 완료 이벤트 발행 (후속 Story 구현)

---

## Backfill / Replay Plan

monolithic-app 운영 데이터를 MSA 서비스로 이관하기 위한 전략이다.
Flyway V001 은 target baseline DDL 만 담당하며, 실제 데이터 이관은 별도 배치 프로세스로 수행한다.

### Source Table Inventory

monolithic-app 의 수거 이벤트 테이블 목록이다.

| source 테이블 | 위치 | 비고 |
|---|---|---|
| `robot_collection_event` | `monolithic-app` JPA Entity: `CollectionEvent.java` | PK `id` (UUID), `robot_id`, `raid_id`, `trash_type`, `count`, `collected_at`, `tile_id`, `collected_lat`, `collected_lng`, `created_at` |

monolithic-app `CollectionEvent` 엔티티 기준 컬럼:

```
id              UUID PRIMARY KEY
robot_id        UUID NOT NULL
raid_id         UUID NULL
trash_type      VARCHAR(40) NOT NULL (enum string)
count           INT NOT NULL DEFAULT 1
collected_at    TIMESTAMPTZ NOT NULL  (컬럼명: collected_at, 필드명: occurredAt)
tile_id         VARCHAR(40) NOT NULL
collected_lat   DOUBLE NULL
collected_lng   DOUBLE NULL
created_at      TIMESTAMPTZ NOT NULL
```

### Target Table Ownership

| target 스키마 | target 테이블 | 소유 서비스 |
|---|---|---|
| `robot_collection` | `collection_events` | robot-collection-service |

### Transform Rule

monolithic `robot_collection_event` → MSA `robot_collection.collection_events` 변환 규칙이다.

| source 컬럼 | target 컬럼 | 변환 규칙 |
|---|---|---|
| `id` | `id` | 1:1 복사 (idempotency key) |
| `robot_id` | `robot_id` | 1:1 복사 |
| `raid_id` | `raid_id` | 1:1 복사 |
| `trash_type` | `trash_type` | enum string 그대로 (PLASTIC/METAL/PAPER/GLASS/ORGANIC/OTHER 매핑 확인 필요) |
| `count` | `count` | 1:1 복사. monolith 도메인 값 (도메인 빌더 default 1) 을 보존하여 "수거 이벤트 수" 와 "수거 개수 합계" 의 의미 분리를 유지한다 |
| `collected_lat` + `collected_lng` | `location` | 두 값이 모두 non-null 이면 `ST_MakePoint(collected_lng, collected_lat)::GEOGRAPHY`, 하나라도 NULL 이면 `location = NULL` 로 적재 (좌표 부재 row 는 GIST 인덱스에서 자동 제외) |
| `collected_at` | `collected_at` | 1:1 복사 |
| `created_at` | `created_at` | 1:1 복사 |
| (없음) | `updated_at` | 모노리스 source 에 별도 수정 시각이 없으므로 backfill 시 `created_at` 과 동일 값으로 적재하거나, 생략 시 V003 default `now()` 를 적용 |
| (없음) | `source` | 모노리스 데이터는 로봇 수거이므로 `'ROBOT_AUTO'` 고정 |
| (없음) | `weight_g` | NULL (모노리스에 없는 컬럼 — 향후 로봇 측에서 수집) |

주의 사항:
- `tile_id` 컬럼은 target 에 두지 않는다. 히트맵 타일 식별자는 lat/lng 와 zoom 단계로 derived 가능하므로 raw fact 만 보존하고 집계는 실시간 쿼리로 처리한다
- `count` 컬럼은 raw fact 보존을 위해 target schema 에 명시적으로 포함된다 (단순히 `COUNT(*)` 로 대체 불가)
- `location` 은 nullable — monolith `collected_lat`/`collected_lng` 가 NULL 인 row 는 target 에도 `location = NULL` 로 그대로 적재. backfill 직전 분포 사전 점검 (lat/lng null 행 비율) 후 product / ops 와 보존 vs 격리 정책 합의
- `trash_type` 매핑: 모노리스 enum 값이 MSA CHECK 제약 (`PLASTIC/METAL/PAPER/GLASS/ORGANIC/OTHER`) 과 일치하는지 backfill 전 검증 필요
- PostGIS extension (`CREATE EXTENSION postgis`) 은 본 service Flyway 가 아닌 **infra 초기화 / DB bootstrap** 단계의 책임이다. prod 환경 Flyway 실행 계정에 superuser 권한이 없을 수 있어 service migration 에서 분리한다

backfill 실행 파라미터:

```
batch_size      : 1000 rows/TX
retry           : exponential backoff (초기 1s, 최대 30s, 최대 5회)
idempotency_key : id (UUID PK) — ON CONFLICT (id) DO NOTHING
```

### Incremental Replay

초기 전체 backfill 완료 후 모노리스와 병행 운영 기간의 증분 이관 방식이다.

- **cursor 기준**: `robot_collection_event.created_at` 오름차순 커서 (마지막 이관된 `created_at` 저장)
- **실행 주기**: 5분 간격 배치 (모노리스 → MSA 동기)
- **중단 기준**: MSA 완전 전환 후 모노리스 쓰기 중단 시점

### Data Parity Query

일별 이벤트 수와 수거 개수 합계를 동시에 비교해 이관 정합성을 검증한다. `count` 컬럼이 도메인 raw fact 이므로 `COUNT(*)` 만 비교하면 row 수가 같아도 합계가 어긋난 케이스를 잡지 못한다.

```sql
-- source (monolithic-app DB)
SELECT DATE_TRUNC('day', collected_at) AS day,
       COUNT(*)                         AS event_cnt,
       SUM(count)                       AS trash_total
FROM   robot_collection_event
GROUP  BY 1
ORDER  BY 1;

-- target (MSA DB)
SELECT DATE_TRUNC('day', collected_at) AS day,
       COUNT(*)                         AS event_cnt,
       SUM(count)                       AS trash_total
FROM   robot_collection.collection_events
GROUP  BY 1
ORDER  BY 1;
```

두 쿼리 결과의 `(day, event_cnt, trash_total)` 튜플 집합이 일치하면 parity 달성이다. `event_cnt` 만 일치하고 `trash_total` 이 어긋나면 `count` 컬럼 매핑 누락 또는 transform 단계 오류가 의심된다.

### Rollback 영향

| 시나리오 | 영향 | 재실행 가능성 |
|---|---|---|
| `collection_events` TRUNCATE | MSA 수거 이력 전체 손실 | 가능 — monolith `robot_collection_event` 데이터로 전체 재실행 |
| 부분 이관 후 중단 | cursor 이전 데이터만 존재 | 가능 — `ON CONFLICT DO NOTHING` 으로 cursor 재실행 안전 |
| monolith 데이터 삭제 후 TRUNCATE | 복구 불가 | 백업 필수 확인 후 실행 |

### Test Data Source

| 항목 | 값 |
|---|---|
| test data source | `synthetic` |
| 생성 방법 | Testcontainers PostgreSQL + PostGIS + Flyway V001 자동 적용 + seed SQL |
| seed 위치 | `src/test/resources/db/testdata/` (후속 테스트 Story에서 작성) |
| 검증 환경 | @SpringBootTest + Testcontainers |

---

## Local Profile 검증 (Eureka + Gateway)

local profile 기동 후 다음 절차로 service discovery / Gateway routing 정합성을 검증한다.

### 사전 조건

1. `docker compose up -d` 로 인프라 기동 (PostgreSQL + PostGIS / Kafka / Eureka)
2. discovery-server bootRun (port 8761)
3. gateway-service bootRun (port 8080)
4. robot-collection-service bootRun (port 8089, profile=local)

### 검증 체크리스트

- [ ] http://localhost:8761 Eureka dashboard 에 `ROBOT-COLLECTION-SERVICE` instance 가 `UP` 상태로 등록됨
- [ ] `GET http://localhost:8080/actuator/gateway/routes` 응답에 `/api/v1/collections/**` 라우트가 `robot-collection-service` 로 매핑되어 있음
- [ ] `GET http://localhost:8080/api/v1/collections/{id}` 가 USER role `AUTH_SESSION` cookie 로 200 OK 반환 (Gateway 경유 — `JwtAuthGlobalFilter` 는 cookie 만 인식, Authorization 헤더 미사용)
- [ ] cookie 없는 요청 → 401 (Gateway 차단)
- [ ] `http/robot-collection-service-smoke.http` 시나리오 전체가 1~4 그룹 모두 통과

### Prod Profile 검증 (DNS contract)

prod 환경에서는 Eureka 의존 없이 K8s Service DNS endpoint contract 를 사용한다.

- [ ] `application.yml` 의 prod profile section (`spring.config.activate.on-profile: prod`) 의 `eureka.client.enabled = false` 가 적용됨
- [ ] datasource / kafka / internal-auth secret 환경 변수 누락 시 application 이 `fail-fast` 로 종료
- [ ] readiness/liveness/startup probe path 가 Infra handoff 문서와 일치 (`/actuator/health/{readiness,liveness}`, startup `/actuator/health`)
- [ ] PostGIS extension 은 DB bootstrap 단계에서 사전 생성 (service migration 책임 외 — Flyway 실행 계정의 superuser 권한 의존성 회피)
- [ ] internal HMAC secret 이 K8s Secret 으로 마운트되고 application properties 로 read

상세 cutover 절차는 [runbook.md](./runbook.md) 참조.
