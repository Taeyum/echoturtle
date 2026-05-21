-- =============================================================================
-- user-service V001: user_core 스키마 초기화
-- Schema: user_core
-- Owner: user_user (pg-init/00-init.sql 에서 GRANT 처리)
-- =============================================================================

CREATE SCHEMA IF NOT EXISTS user_core;

-- -----------------------------------------------------------------------------
-- 1. users 테이블
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_core.users (
    id           UUID         NOT NULL,
    account_state VARCHAR(16)  NOT NULL DEFAULT 'GUEST',
    role         VARCHAR(32)  NOT NULL DEFAULT 'USER',
    nickname     VARCHAR(64)  NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT users_pkey PRIMARY KEY (id),
    CONSTRAINT users_account_state_chk CHECK (account_state IN ('GUEST', 'REGISTERED')),
    CONSTRAINT users_role_chk CHECK (role IN ('USER', 'ADMIN'))
);

COMMENT ON TABLE  user_core.users IS '사용자 기본 정보 — user-service 단독 소유';
COMMENT ON COLUMN user_core.users.id            IS 'UUIDv7 (애플리케이션 발급)';
COMMENT ON COLUMN user_core.users.account_state IS '계정 상태: GUEST(최초) | REGISTERED(소셜 로그인 완료)';
COMMENT ON COLUMN user_core.users.role          IS '권한: USER | ADMIN';
COMMENT ON COLUMN user_core.users.nickname      IS '사용자 닉네임 (REGISTERED 이후 설정 가능)';

-- -----------------------------------------------------------------------------
-- 2. user_oauth_links 테이블
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_core.user_oauth_links (
    id           UUID         NOT NULL,
    user_id      UUID         NOT NULL,
    provider     VARCHAR(32)  NOT NULL,
    provider_sub VARCHAR(128) NOT NULL,
    linked_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT user_oauth_links_pkey PRIMARY KEY (id),
    CONSTRAINT user_oauth_links_user_fk FOREIGN KEY (user_id)
        REFERENCES user_core.users (id) ON DELETE CASCADE,
    CONSTRAINT user_oauth_unique UNIQUE (provider, provider_sub),
    CONSTRAINT user_oauth_provider_chk CHECK (provider IN ('GOOGLE', 'KAKAO', 'NAVER'))
);

CREATE INDEX IF NOT EXISTS user_oauth_user_idx ON user_core.user_oauth_links (user_id);

COMMENT ON TABLE  user_core.user_oauth_links IS '사용자 소셜 OAuth 연결 정보';
COMMENT ON COLUMN user_core.user_oauth_links.provider     IS '제공자: GOOGLE | KAKAO | NAVER';
COMMENT ON COLUMN user_core.user_oauth_links.provider_sub IS '제공자 sub claim (OAuth 고유 식별자)';

-- -----------------------------------------------------------------------------
-- 3. notifications 테이블
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_core.notifications (
    id              UUID         NOT NULL,
    recipient_id    UUID         NOT NULL,
    notification_type VARCHAR(64)  NOT NULL,
    title           VARCHAR(256) NOT NULL,
    body            TEXT         NOT NULL,
    action_url      VARCHAR(512) NULL,
    is_read         BOOLEAN      NOT NULL DEFAULT false,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT notifications_pkey PRIMARY KEY (id),
    CONSTRAINT notifications_recipient_fk FOREIGN KEY (recipient_id)
        REFERENCES user_core.users (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS notifications_recipient_idx     ON user_core.notifications (recipient_id);
CREATE INDEX IF NOT EXISTS notifications_created_at_idx   ON user_core.notifications (recipient_id, created_at DESC);
CREATE INDEX IF NOT EXISTS notifications_unread_idx       ON user_core.notifications (recipient_id, is_read)
    WHERE is_read = false;

COMMENT ON TABLE  user_core.notifications IS '사용자 알림 수신함 (notification module)';
COMMENT ON COLUMN user_core.notifications.notification_type IS '알림 유형 (RAID_COMPLETED, PHOTO_CONFIRMED 등)';
COMMENT ON COLUMN user_core.notifications.recipient_id      IS '수신 사용자 ID (users.id FK)';
COMMENT ON COLUMN user_core.notifications.is_read           IS '읽음 여부';

-- -----------------------------------------------------------------------------
-- 4. notification_preferences 테이블
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS user_core.notification_preferences (
    user_id              UUID     NOT NULL,
    raid_events_enabled  BOOLEAN  NOT NULL DEFAULT true,
    chat_events_enabled  BOOLEAN  NOT NULL DEFAULT true,
    system_enabled       BOOLEAN  NOT NULL DEFAULT true,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT notification_preferences_pkey PRIMARY KEY (user_id),
    CONSTRAINT notification_preferences_user_fk FOREIGN KEY (user_id)
        REFERENCES user_core.users (id) ON DELETE CASCADE
);

COMMENT ON TABLE user_core.notification_preferences IS '사용자별 알림 수신 설정';

-- -----------------------------------------------------------------------------
-- 5. outbox_events 테이블 (common-event Outbox 패턴)
-- -----------------------------------------------------------------------------
CREATE SEQUENCE IF NOT EXISTS user_core.outbox_events_id_seq START 1 INCREMENT 50;

CREATE TABLE IF NOT EXISTS user_core.outbox_events (
    id             BIGINT       NOT NULL DEFAULT nextval('user_core.outbox_events_id_seq'),
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id   VARCHAR(36)  NOT NULL,
    event_type     VARCHAR(200) NOT NULL,
    payload        TEXT         NOT NULL,
    partition_key  VARCHAR(36)  NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at   TIMESTAMPTZ  NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    traceparent    VARCHAR(64)  NULL,
    correlation_id VARCHAR(64)  NULL,

    CONSTRAINT outbox_events_pkey PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS outbox_events_unpublished_idx ON user_core.outbox_events (created_at)
    WHERE published_at IS NULL;

COMMENT ON TABLE  user_core.outbox_events IS 'Transactional Outbox — Kafka 발행 전 임시 저장';
