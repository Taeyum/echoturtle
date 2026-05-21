# engagement-service 데이터 Backfill / Replay 운영 절차

> monolithic-app PostgreSQL DB에서 engagement-service 전용 `engagement` 스키마로
> 기존 데이터를 안전하게 이전하기 위한 절차 명세.

---

## 1. Source 테이블 Inventory

| Source 테이블 (monolith public 스키마) | Target 테이블 (engagement 스키마) | 비고 |
|---|---|---|
| `public.engagement_raid` | `engagement.raids` | creator_id FK → user-service UUID |
| `public.engagement_participation` | `engagement.engagement_participation` | raid_id FK 정합 필수 |
| `public.engagement_turtle` | `engagement.turtle_stats` | 컬럼명 변경: exp→exp, 동일 |
| `public.engagement_badge` | `engagement.badges` | 마스터 데이터 (시드 포함) |
| `public.engagement_user_badge` | `engagement.user_badges` | badge_id FK 정합 필수, raid_id NULL |

### 1.1 Source 추출 쿼리 예시

```sql
-- Source inventory 확인 (monolith DB)
SELECT
    'engagement_raid'          AS table_name, COUNT(*) AS row_count FROM public.engagement_raid
UNION ALL
SELECT 'engagement_participation', COUNT(*) FROM public.engagement_participation
UNION ALL
SELECT 'engagement_turtle',        COUNT(*) FROM public.engagement_turtle
UNION ALL
SELECT 'engagement_badge',         COUNT(*) FROM public.engagement_badge
UNION ALL
SELECT 'engagement_user_badge',    COUNT(*) FROM public.engagement_user_badge;
```

---

## 2. Target 테이블 Ownership

engagement-service V001 스키마가 소유하는 테이블:

| Target 테이블 | PK 전략 | Owner 서비스 | 읽기 허용 |
|---|---|---|---|
| `engagement.raids` | UUIDv7 (app 발급) | engagement-service | 없음 |
| `engagement.engagement_participation` | UUIDv7 (app 발급) | engagement-service | 없음 |
| `engagement.turtle_stats` | user_id (UUID) | engagement-service | 없음 |
| `engagement.badges` | UUIDv7 (app 발급) | engagement-service | 없음 |
| `engagement.user_badges` | UUIDv7 (app 발급) | engagement-service | 없음 |

---

## 3. Transform 규칙

### 3.1 raids

| Source 컬럼 | Target 컬럼 | Transform |
|---|---|---|
| `id` | `id` | 동일 (UUIDv7 보존) |
| `raid_type` | `raid_type` | 동일 — OFFICIAL/CITIZEN |
| `creator_id` | `creator_id` | 동일 (NULL 허용) |
| `status` | `status` | 동일 — SCHEDULED/ACTIVE/COMPLETED/CANCELLED |
| `title` | `title` | 동일 |
| `description` | `description` | 동일 |
| `location_name` | `location_name` | 동일 |
| `location_lat` | `location_lat` | 동일 |
| `location_lng` | `location_lng` | 동일 |
| `capacity` | `capacity` | 동일 |
| `scheduled_at` | `scheduled_at` | 동일 |
| `start_at` | `start_at` | 동일 |
| `end_at` | `end_at` | 동일 |
| `cancelled_at` | `cancelled_at` | 동일 |
| `active_qr_token_hash` | `active_qr_token_hash` | 동일 (NULL 허용) |
| `active_qr_issued_at` | `active_qr_issued_at` | 동일 |
| `active_qr_expires_at` | `active_qr_expires_at` | 동일 |
| `created_at` | `created_at` | 동일 |
| `updated_at` | `updated_at` | 동일 |

### 3.2 engagement_participation

| Source 컬럼 | Target 컬럼 | Transform |
|---|---|---|
| 모든 컬럼 | 동일명 컬럼 | 동일 — qr_token_used NULL 허용 |

### 3.3 turtle_stats

| Source 컬럼 (engagement_turtle) | Target 컬럼 (turtle_stats) | Transform |
|---|---|---|
| `user_id` | `user_id` | 동일 |
| `level` | `level` | 동일 |
| `exp` | `exp` | 동일 |
| `total_pickups` | `total_pickups` | 동일 |
| `total_points` | `total_points` | 동일 |
| `version` | `version` | 동일 (Optimistic Lock 값 보존) |
| `created_at` | `created_at` | 동일 |
| `updated_at` | `updated_at` | 동일 |

### 3.4 badges

| Source 컬럼 (engagement_badge) | Target 컬럼 (badges) | Transform |
|---|---|---|
| 모든 컬럼 | 동일명 컬럼 | 동일 |

### 3.5 user_badges

| Source 컬럼 (engagement_user_badge) | Target 컬럼 (user_badges) | Transform |
|---|---|---|
| `id` | `id` | 동일 |
| `user_id` | `user_id` | 동일 |
| `badge_id` | `badge_id` | 동일 |
| `awarded_at` | `awarded_at` | 동일 |
| (없음) | `raid_id` | NULL 기본값 — 레이드 무관 뱃지 이전 시 NULL |

---

## 4. Backfill 실행 전략

### 4.1 배치 크기 및 멱등성

- 배치 단위: 500 row (단일 트랜잭션 1,000건 미만 원칙)
- 멱등성 키: PK (`id`) — `INSERT ... ON CONFLICT (id) DO NOTHING`으로 재실행 안전 보장
- Retry: 3회, 5초 간격 (일시적 DB 잠금 대응)

### 4.2 실행 순서 (FK 의존성)

```
1. badges           (FK 없음 — 먼저 이전)
2. raids            (FK 없음)
3. turtle_stats     (FK 없음)
4. engagement_participation  (raids FK)
5. user_badges      (badges FK, raids FK)
```

### 4.3 Backfill SQL 템플릿

```sql
-- badges 이전 (monolith DB에서 실행)
INSERT INTO engagement.badges (id, code, title, description, icon_url, point_threshold, created_at)
SELECT id, code, title, description, icon_url, point_threshold, created_at
FROM public.engagement_badge
ON CONFLICT (id) DO NOTHING;

-- raids 이전
INSERT INTO engagement.raids (
    id, raid_type, creator_id, status, title, description,
    location_name, location_lat, location_lng, capacity,
    scheduled_at, start_at, end_at, cancelled_at,
    active_qr_token_hash, active_qr_issued_at, active_qr_expires_at,
    created_at, updated_at
)
SELECT
    id, raid_type, creator_id, status, title, description,
    location_name, location_lat, location_lng, capacity,
    scheduled_at, start_at, end_at, cancelled_at,
    active_qr_token_hash, active_qr_issued_at, active_qr_expires_at,
    created_at, updated_at
FROM public.engagement_raid
ON CONFLICT (id) DO NOTHING;

-- turtle_stats 이전
INSERT INTO engagement.turtle_stats (
    user_id, level, exp, total_pickups, total_points, version, created_at, updated_at
)
SELECT user_id, level, exp, total_pickups, total_points, version, created_at, updated_at
FROM public.engagement_turtle
ON CONFLICT (user_id) DO NOTHING;

-- engagement_participation 이전
INSERT INTO engagement.engagement_participation (
    id, raid_id, user_id, actor_state_at_creation, status,
    qr_token_used, applied_at, verified_at, completed_at, cancelled_at,
    created_at, updated_at
)
SELECT
    id, raid_id, user_id, actor_state_at_creation, status,
    qr_token_used, applied_at, verified_at, completed_at, cancelled_at,
    created_at, updated_at
FROM public.engagement_participation
ON CONFLICT (id) DO NOTHING;

-- user_badges 이전 (raid_id는 NULL로 이전 — 출처 테이블에 raid_id 없음)
INSERT INTO engagement.user_badges (id, user_id, badge_id, raid_id, awarded_at)
SELECT id, user_id, badge_id, NULL, awarded_at
FROM public.engagement_user_badge
ON CONFLICT (id) DO NOTHING;
```

---

## 5. Incremental Replay (이전 이후 신규 데이터)

Backfill 완료 후 monolith가 계속 운영되는 기간 동안 신규 데이터를 replay한다.

### 5.1 Replay 전략

- **방법**: `created_at > :last_replayed_at` 조건으로 증분 추출
- **기준 컬럼**: `created_at` (인덱스 존재)
- **주기**: 배포 직전 최종 replay 실행 (zero-data-loss 목표)
- **병행 운영 기간**: monolith 운영 종료 확인 후 replay 중단

### 5.2 Replay 포인트 기록

```sql
-- 마지막 replay 시각 추적 (engagement-service 내부 관리)
-- target: engagement.raids 기준
SELECT MAX(created_at) AS last_replayed_at FROM engagement.raids;
```

---

## 6. Data Parity 검증 쿼리

Backfill / Replay 완료 후 row 수 및 최신 레코드 일치를 검증한다.

```sql
-- Row 수 비교 (monolith DB ↔ engagement DB 동시 실행)
-- [monolith]
SELECT
    (SELECT COUNT(*) FROM public.engagement_raid)        AS raids,
    (SELECT COUNT(*) FROM public.engagement_participation) AS participations,
    (SELECT COUNT(*) FROM public.engagement_turtle)      AS turtle_stats,
    (SELECT COUNT(*) FROM public.engagement_badge)       AS badges,
    (SELECT COUNT(*) FROM public.engagement_user_badge)  AS user_badges;

-- [engagement-service DB]
SELECT
    (SELECT COUNT(*) FROM engagement.raids)                    AS raids,
    (SELECT COUNT(*) FROM engagement.engagement_participation) AS participations,
    (SELECT COUNT(*) FROM engagement.turtle_stats)             AS turtle_stats,
    (SELECT COUNT(*) FROM engagement.badges)                   AS badges,
    (SELECT COUNT(*) FROM engagement.user_badges)              AS user_badges;

-- 최신 레코드 일치 검증 (raids 기준)
-- [monolith] 최근 5건
SELECT id, status, updated_at FROM public.engagement_raid ORDER BY updated_at DESC LIMIT 5;
-- [engagement-service] 동일 ID 조회
SELECT id, status, updated_at FROM engagement.raids ORDER BY updated_at DESC LIMIT 5;
```

---

## 7. Rollback 계획

| 시나리오 | 대응 |
|---|---|
| Backfill 중 오류 | `ON CONFLICT DO NOTHING` 멱등성으로 재실행 가능 |
| 잘못된 Transform으로 인한 데이터 오염 | `TRUNCATE engagement.<table> RESTART IDENTITY CASCADE` 후 재실행 |
| engagement-service 배포 롤백 | monolith 재활성화 후 engagement 스키마는 건드리지 않음 (idempotent re-backfill 가능) |
| Flyway migration 롤백 불가 상황 | 보정 마이그레이션 V002__fix_*.sql 작성 — 기존 V001 수정 절대 금지 |

---

## 8. 테스트 데이터 소스

- **환경**: `synthetic` (Testcontainers 기반 PostgreSQL + seed SQL)
- **seed**: `V001__init_schema.sql` 실행 후 `V001_test_seed.sql` (별도 test/resources) 추가 예정
- **prod 검증**: prod_snapshot_masked 스냅샷 기반 dry-run (MR-4 이후)
