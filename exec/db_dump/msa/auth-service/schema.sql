-- =====================================================
-- MSA auth-service — Schema
-- Generated from Flyway migrations (concatenated in version order).
-- DO NOT EDIT MANUALLY. Re-run aggregator if migrations change.
-- =====================================================


-- -----------------------------------------------------
-- source: V001__init_schema.sql
-- -----------------------------------------------------
-- auth 스키마 초기화
-- auth-service 소유 테이블: refresh_token_families, refresh_tokens, outbox_events

CREATE SCHEMA IF NOT EXISTS auth;

-- ── Refresh Token Family ──────────────────────────────────────────────────────
-- Refresh Token Rotation 의 family 단위 관리 테이블.
-- family 단위로 revoke 하여 탈취 감지 시 전체 무효화를 수행한다.
-- created_at / updated_at : BaseEntity JPA Auditing 컬럼 (BaseEntity 상속 정합)
CREATE TABLE IF NOT EXISTS auth.refresh_token_families (
    id                UUID        PRIMARY KEY,
    user_id           UUID        NOT NULL,
    device_fingerprint VARCHAR(128),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_rotated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_at        TIMESTAMPTZ NULL
);

CREATE INDEX IF NOT EXISTS rtf_user_idx
    ON auth.refresh_token_families (user_id);

-- ── Refresh Token ─────────────────────────────────────────────────────────────
-- 개별 Refresh Token (jti) 관리 테이블.
-- rotated_to 를 통해 rotation 체인을 추적한다.
-- created_at / updated_at : BaseEntity JPA Auditing 컬럼 (BaseEntity 상속 정합)
CREATE TABLE IF NOT EXISTS auth.refresh_tokens (
    jti         UUID        PRIMARY KEY,
    family_id   UUID        NOT NULL REFERENCES auth.refresh_token_families (id),
    at_jti      UUID        NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    issued_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at  TIMESTAMPTZ NOT NULL,
    rotated_to  UUID        NULL,
    revoked_at  TIMESTAMPTZ NULL
);

CREATE INDEX IF NOT EXISTS rt_family_idx
    ON auth.refresh_tokens (family_id);

CREATE INDEX IF NOT EXISTS rt_expires_idx
    ON auth.refresh_tokens (expires_at)
    WHERE revoked_at IS NULL;

-- ── Outbox Events ─────────────────────────────────────────────────────────────
-- Transactional Outbox 패턴 메시지 저장 테이블 (common-event OutboxEntity).
-- SEQUENCE 전략으로 JPA batch insert 를 지원한다.
CREATE SEQUENCE IF NOT EXISTS auth.outbox_events_id_seq
    START WITH 1
    INCREMENT BY 50;

CREATE TABLE IF NOT EXISTS auth.outbox_events (
    id              BIGINT      PRIMARY KEY DEFAULT nextval('auth.outbox_events_id_seq'),
    aggregate_type  VARCHAR(100) NOT NULL,
    aggregate_id    VARCHAR(36)  NOT NULL,
    event_type      VARCHAR(200) NOT NULL,
    payload         TEXT         NOT NULL,
    partition_key   VARCHAR(36)  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at    TIMESTAMPTZ  NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    traceparent     VARCHAR(64)  NULL,
    correlation_id  VARCHAR(64)  NULL
);

CREATE INDEX IF NOT EXISTS outbox_unpublished_idx
    ON auth.outbox_events (created_at)
    WHERE published_at IS NULL;

-- ── ShedLock ──────────────────────────────────────────────────────────────────
-- PollingOutboxRelay multi-pod 중복 방어용 분산 락 테이블.
CREATE TABLE IF NOT EXISTS auth.shedlock (
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMPTZ  NOT NULL,
    locked_at  TIMESTAMPTZ  NOT NULL,
    locked_by  VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);


-- -----------------------------------------------------
-- source: V002__outbox_events_topic.sql
-- -----------------------------------------------------
-- outbox_events.topic 컬럼 신규 — common-event OutboxEntity 의 topic 컬럼 신규 도입에 따른
-- auth schema 정합. 미적용 시 application 부팅 후 outbox insert / relay select 가
-- "column \"topic\" does not exist" SQL 오류를 일으킨다.
--
-- backfill safe 흐름 (engagement V003 와 동일):
--   1) ADD COLUMN topic VARCHAR(200) (nullable)
--   2) UPDATE topic = event_type (기존 row 의 topic 을 event_type 값으로 backfill —
--      auth-service 는 단일 이벤트 per topic 구조라 의미 동일)
--   3) ALTER COLUMN topic SET NOT NULL
ALTER TABLE auth.outbox_events
    ADD COLUMN topic VARCHAR(200);

UPDATE auth.outbox_events
   SET topic = event_type
 WHERE topic IS NULL;

ALTER TABLE auth.outbox_events
    ALTER COLUMN topic SET NOT NULL;

