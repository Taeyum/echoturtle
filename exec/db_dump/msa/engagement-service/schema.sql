-- =====================================================
-- MSA engagement-service — Schema
-- Generated from Flyway migrations (concatenated in version order).
-- DO NOT EDIT MANUALLY. Re-run aggregator if migrations change.
-- =====================================================


-- -----------------------------------------------------
-- source: V001__init_schema.sql
-- -----------------------------------------------------
-- engagement 스키마 초기화
-- engagement-service 소유 테이블: raids, engagement_participation, turtle_stats,
--                                  badges, user_badges, outbox_events, shedlock
--
-- 모든 PK: UUIDv7 (애플리케이션(UuidV7Generator)에서 발급)
-- 시각 컬럼: TIMESTAMPTZ (UTC 기준)
-- monolithic-app V1__init_schema.sql 기준 column type/제약 1:1 정합

CREATE SCHEMA IF NOT EXISTS engagement;

-- ── Raids ──────────────────────────────────────────────────────────────────────
-- 레이드 SoR 테이블 (Aggregate Root).
-- monolith engagement_raid 1:1 정합.
-- active_qr_* 컬럼: 진행 중 QR 세션 (ACTIVE 상태에서만 non-null).
CREATE TABLE IF NOT EXISTS engagement.raids (
    id                    UUID          PRIMARY KEY,
    raid_type             VARCHAR(16)   NOT NULL
                              CONSTRAINT raids_type_chk
                              CHECK (raid_type IN ('OFFICIAL', 'CITIZEN')),
    creator_id            UUID          NULL,
    status                VARCHAR(16)   NOT NULL DEFAULT 'SCHEDULED'
                              CONSTRAINT raids_status_chk
                              CHECK (status IN ('SCHEDULED', 'ACTIVE', 'COMPLETED', 'CANCELLED')),
    title                 VARCHAR(120)  NOT NULL,
    description           TEXT          NULL,
    location_name         VARCHAR(120)  NULL,
    location_lat          DOUBLE PRECISION NULL,
    location_lng          DOUBLE PRECISION NULL,
    capacity              INTEGER       NOT NULL DEFAULT 30,
    scheduled_at          TIMESTAMPTZ   NOT NULL,
    start_at              TIMESTAMPTZ   NULL,
    end_at                TIMESTAMPTZ   NULL,
    cancelled_at          TIMESTAMPTZ   NULL,
    active_qr_token_hash  VARCHAR(64)   NULL,
    active_qr_issued_at   TIMESTAMPTZ   NULL,
    active_qr_expires_at  TIMESTAMPTZ   NULL,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS raids_status_start_idx
    ON engagement.raids (status, start_at DESC);

CREATE INDEX IF NOT EXISTS raids_type_status_idx
    ON engagement.raids (raid_type, status, start_at);

-- ── Engagement Participation ───────────────────────────────────────────────────
-- 레이드 참여 SoR 테이블.
-- monolith engagement_participation 1:1 정합.
-- qr_token_used: 인증 시 사용한 QR 토큰 해시.
CREATE TABLE IF NOT EXISTS engagement.engagement_participation (
    id                       UUID         PRIMARY KEY,
    raid_id                  UUID         NOT NULL REFERENCES engagement.raids (id),
    user_id                  UUID         NOT NULL,
    actor_state_at_creation  VARCHAR(16)  NOT NULL
                                 CONSTRAINT participation_state_chk
                                 CHECK (actor_state_at_creation IN ('GUEST', 'REGISTERED')),
    status                   VARCHAR(16)  NOT NULL
                                 CONSTRAINT participation_status_chk
                                 CHECK (status IN ('APPLIED', 'VERIFIED', 'COMPLETED', 'CANCELLED')),
    qr_token_used            VARCHAR(255) NULL,
    applied_at               TIMESTAMPTZ  NOT NULL DEFAULT now(),
    verified_at              TIMESTAMPTZ  NULL,
    completed_at             TIMESTAMPTZ  NULL,
    cancelled_at             TIMESTAMPTZ  NULL,
    created_at               TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at               TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT participation_unique UNIQUE (raid_id, user_id)
);

CREATE INDEX IF NOT EXISTS participation_user_applied_idx
    ON engagement.engagement_participation (user_id, applied_at DESC);

CREATE INDEX IF NOT EXISTS participation_raid_status_idx
    ON engagement.engagement_participation (raid_id, status);

-- ── Turtle Stats ───────────────────────────────────────────────────────────────
-- 사용자별 거북이 통계 SoR 테이블 (PK = user_id).
-- monolith engagement_turtle 1:1 정합.
-- version: @Version Optimistic Lock 컬럼.
CREATE TABLE IF NOT EXISTS engagement.turtle_stats (
    user_id       UUID        PRIMARY KEY,
    level         INTEGER     NOT NULL DEFAULT 1,
    exp           INTEGER     NOT NULL DEFAULT 0,
    total_pickups INTEGER     NOT NULL DEFAULT 0,
    total_points  INTEGER     NOT NULL DEFAULT 0,
    version       BIGINT      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ── Badges ─────────────────────────────────────────────────────────────────────
-- 뱃지 마스터 데이터 SoR 테이블.
-- monolith engagement_badge 1:1 정합.
CREATE TABLE IF NOT EXISTS engagement.badges (
    id              UUID         PRIMARY KEY,
    code            VARCHAR(40)  NOT NULL UNIQUE,
    title           VARCHAR(80)  NOT NULL,
    description     VARCHAR(200) NULL,
    icon_url        VARCHAR(255) NULL,
    point_threshold INTEGER      NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- ── User Badges ────────────────────────────────────────────────────────────────
-- 사용자 획득 뱃지 SoR 테이블.
-- monolith engagement_user_badge 1:1 정합.
-- raid_id: NULL 허용 — 레이드 무관 뱃지(자동 수여) 가능성 보존.
CREATE TABLE IF NOT EXISTS engagement.user_badges (
    id         UUID        PRIMARY KEY,
    user_id    UUID        NOT NULL,
    badge_id   UUID        NOT NULL REFERENCES engagement.badges (id),
    raid_id    UUID        NULL REFERENCES engagement.raids (id),
    awarded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT user_badge_uk UNIQUE (user_id, badge_id)
);

CREATE INDEX IF NOT EXISTS user_badge_user_idx
    ON engagement.user_badges (user_id);

-- ── Outbox Events ──────────────────────────────────────────────────────────────
-- Transactional Outbox 패턴 메시지 저장 테이블 (common-event OutboxEntity).
-- SEQUENCE 전략으로 JPA batch insert 를 지원한다.
-- robot-device-service V001 outbox_events 스키마 1:1 정합.
CREATE SEQUENCE IF NOT EXISTS engagement.outbox_events_id_seq
    START WITH 1
    INCREMENT BY 50;

CREATE TABLE IF NOT EXISTS engagement.outbox_events (
    id             BIGINT       PRIMARY KEY DEFAULT nextval('engagement.outbox_events_id_seq'),
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id   VARCHAR(36)  NOT NULL,
    event_type     VARCHAR(200) NOT NULL,
    payload        TEXT         NOT NULL,
    partition_key  VARCHAR(36)  NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at   TIMESTAMPTZ  NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    traceparent    VARCHAR(64)  NULL,
    correlation_id VARCHAR(64)  NULL
);

CREATE INDEX IF NOT EXISTS outbox_unpublished_idx
    ON engagement.outbox_events (created_at)
    WHERE published_at IS NULL;

-- ── ShedLock ───────────────────────────────────────────────────────────────────
-- PollingOutboxRelay multi-pod 중복 방어용 분산 락 테이블.
CREATE TABLE IF NOT EXISTS engagement.shedlock (
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMPTZ  NOT NULL,
    locked_at  TIMESTAMPTZ  NOT NULL,
    locked_by  VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);


-- -----------------------------------------------------
-- source: V002__raids_scheduler_idx.sql
-- -----------------------------------------------------
-- 만료 SCHEDULED 자동 취소 / 만료 ACTIVE 자동 완료 scheduler 가 매 분 cron 으로 실행되는
-- query 패턴 (status + end_at < now ORDER BY id ASC) 의 인덱스 정합.
--
-- 기존 raids_status_start_idx (status, start_at DESC) 는 lifecycle 조회용이며,
-- scheduler 의 end_at < now 조건과 id ASC 정렬을 동시에 만족하지 못해 full table scan 위험이 있다.
CREATE INDEX IF NOT EXISTS raids_scheduler_idx
    ON engagement.raids (status, end_at, id);


-- -----------------------------------------------------
-- source: V003__outbox_events_topic.sql
-- -----------------------------------------------------
-- outbox_events.topic 컬럼 신규 — Kafka topic 과 CloudEvents ce_type 의미 분리.
-- 기존 outbox 모델은 event_type 단일 필드를 둘 다로 사용했으나 같은 lifecycle topic 안의
-- 서로 다른 도메인 이벤트(created/activated/completed/cancelled)를 consumer 가 ce_type 으로
-- 분기할 수 없는 결함이 발견되어 분리한다.
--
-- backfill safe 흐름 — 운영 outbox 에 미발행 row 가 남아 있어도 topic = '' (빈 문자열) 로
-- 적재되어 relay 가 빈 topic 으로 Kafka 발행을 시도하는 사고를 차단한다.
--   1) ADD COLUMN topic VARCHAR(200) (nullable)
--   2) UPDATE topic = event_type (기존 row 의 topic 을 event_type 값으로 backfill —
--      현재 모델에서 event_type 이 topic 역할도 겸했으므로 동일 값으로 안전)
--   3) ALTER COLUMN topic SET NOT NULL (이후 application 코드는 항상 topic 을 채우도록 강제)
ALTER TABLE engagement.outbox_events
    ADD COLUMN topic VARCHAR(200);

UPDATE engagement.outbox_events
   SET topic = event_type
 WHERE topic IS NULL;

ALTER TABLE engagement.outbox_events
    ALTER COLUMN topic SET NOT NULL;


-- -----------------------------------------------------
-- source: V004__raid_trash_summary.sql
-- -----------------------------------------------------
-- raid 별 쓰레기 종류 집계 테이블.
-- robot-collection-service 가 발행하는 turtle.collection.recorded.v1 이벤트를 기반으로
-- engagement-service 가 raid 별 trash_type 카운트를 UPSERT 방식으로 누적한다.
-- PK: (raid_id, trash_type) 복합키. trash_type 은 6종 로봇 수거 분류에 한정한다.
-- TrashReportType (9종 IoT vision) 과는 별개의 집계 단위이다.
-- raid_id 단일 컬럼 조회는 PK left-prefix 가 이미 처리하므로 별도 index 를 두지 않는다.

CREATE TABLE engagement.raid_trash_summary (
    raid_id    UUID         NOT NULL,
    trash_type VARCHAR(16)  NOT NULL,
    count      INT          NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (raid_id, trash_type),
    CONSTRAINT raid_trash_summary_chk
        CHECK (trash_type IN ('PLASTIC', 'METAL', 'PAPER', 'GLASS', 'ORGANIC', 'OTHER'))
);


-- -----------------------------------------------------
-- source: V007__raids_active_qr_url.sql
-- -----------------------------------------------------
-- raids 테이블에 active_qr_url 컬럼 추가.
-- host-qr GET endpoint 가 raw 토큰 없이 현재 QR URL 을 조회할 수 있도록
-- activate / reissue 시 URL 을 함께 저장한다.

ALTER TABLE engagement.raids
    ADD COLUMN active_qr_url VARCHAR(512) NULL;


-- -----------------------------------------------------
-- source: V008__create_cumulative_ranking_snapshot.sql
-- -----------------------------------------------------
-- engagement_cumulative_ranking_snapshot 테이블 신설.
-- monolithic-app V12__rename_ranking_snapshot_to_cumulative.sql 최종 스키마를 기준으로 생성한다.
-- (snapshot_date, user_id) 복합 PK, KST 00:00 스케줄러가 매일 갱신한다.

CREATE TABLE IF NOT EXISTS engagement.engagement_cumulative_ranking_snapshot (
    snapshot_date DATE        NOT NULL,
    user_id       UUID        NOT NULL,
    rank          INTEGER     NOT NULL,
    points        INTEGER     NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_cumulative_ranking_snapshot PRIMARY KEY (snapshot_date, user_id)
);

CREATE INDEX IF NOT EXISTS cumulative_ranking_snapshot_points_idx
    ON engagement.engagement_cumulative_ranking_snapshot (snapshot_date, points DESC);


-- -----------------------------------------------------
-- source: V009__processed_event_id.sql
-- -----------------------------------------------------
-- Kafka consumer 멱등성 보장용 processed_event_id 테이블.
-- event_id (CloudEvents 봉투 id 필드) 를 PK 로 삽입하여 중복 처리를 차단한다.
-- at-least-once 환경에서 동일 이벤트가 재전달되면 INSERT 가 PK 충돌로 실패하고
-- consumer 는 silent skip 처리한다.

CREATE TABLE IF NOT EXISTS engagement.processed_event_id (
    event_id     UUID        NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_processed_event_id PRIMARY KEY (event_id)
);


-- -----------------------------------------------------
-- source: V010__create_activity_log_table.sql
-- -----------------------------------------------------
-- 사용자 활동 로그 테이블 — 마이페이지 '최근 활동' 의 SoR.
-- monolithic V1__init_schema.sql + V11__add_activity_log_dedup_key.sql 을 통합한 정의.
-- cross-service FK (REFERENCES users(id)) 는 제거 — user_id 는 application-level 정합 책임.

CREATE TABLE IF NOT EXISTS engagement.activity_log (
    id                    UUID         NOT NULL,
    user_id               UUID         NOT NULL,
    activity_type         VARCHAR(40)  NOT NULL,
    ref_id                UUID         NULL,
    earned_points         INTEGER      NOT NULL DEFAULT 0,
    point_policy_version  VARCHAR(20)  NULL,
    description           VARCHAR(255) NULL,
    dedup_key             VARCHAR(255) NULL,
    occurred_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_activity_log PRIMARY KEY (id)
);

-- UUIDv7 id DESC cursor pagination 최적화.
CREATE INDEX IF NOT EXISTS activity_log_user_id_desc_idx
    ON engagement.activity_log (user_id, id DESC);

-- dedup_key 가 NOT NULL 인 경우만 전역 UNIQUE — 중복 적재 차단 (멱등성 키).
-- BADGE_AWARDED 같이 dedup_key 가 NULL 인 row 는 중복 허용.
CREATE UNIQUE INDEX IF NOT EXISTS uq_activity_log_dedup_key
    ON engagement.activity_log (dedup_key)
    WHERE dedup_key IS NOT NULL;

