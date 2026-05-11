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
