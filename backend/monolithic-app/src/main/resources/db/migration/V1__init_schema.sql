-- =====================================================
-- V1 Initial Schema for Monolithic Demo App
-- - PostgreSQL 16+
-- - 모든 PK는 UUIDv7 (애플리케이션에서 발급)
-- - 시각은 TIMESTAMPTZ 사용 (UTC)
-- =====================================================

-- 확장: pgcrypto 는 gen_random_uuid() 제공 (UUIDv4 백업)
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- =====================================================
-- 1. USER 도메인
-- =====================================================

CREATE TABLE users (
    id              UUID        PRIMARY KEY,
    account_state   VARCHAR(16) NOT NULL,
    role            VARCHAR(16),
    guest_id        UUID,
    email           VARCHAR(255),
    display_name    VARCHAR(50),
    promoted_at     TIMESTAMPTZ,
    anonymized_at   TIMESTAMPTZ,
    last_active_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT users_account_state_chk CHECK (account_state IN ('GUEST','REGISTERED')),
    CONSTRAINT users_role_chk          CHECK (role IS NULL OR role IN ('USER','ADMIN','SUPER_ADMIN','RAID_MANAGER')),
    CONSTRAINT users_state_role_consistency CHECK (
        (account_state = 'GUEST'
            AND role IS NULL
            AND guest_id IS NOT NULL
            AND email IS NULL
            AND promoted_at IS NULL)
        OR
        (account_state = 'REGISTERED'
            AND role IS NOT NULL
            AND email IS NOT NULL
            AND promoted_at IS NOT NULL)
        OR
        -- 익명화된 row (탈퇴 후) — anonymized_at 설정 시 PII 모두 NULL
        (anonymized_at IS NOT NULL
            AND email IS NULL
            AND display_name IS NULL
            AND guest_id IS NULL)
    )
);

CREATE UNIQUE INDEX users_guest_id_uk
    ON users (guest_id) WHERE guest_id IS NOT NULL;
CREATE UNIQUE INDEX users_email_uk
    ON users (LOWER(email)) WHERE email IS NOT NULL AND anonymized_at IS NULL;
CREATE INDEX users_account_state_last_active_idx
    ON users (account_state, last_active_at);

-- OAuth provider 연결 (multiple provider per user 가능)
CREATE TABLE user_oauth_link (
    id           UUID        PRIMARY KEY,
    user_id      UUID        NOT NULL REFERENCES users(id),
    provider     VARCHAR(16) NOT NULL,
    external_id  VARCHAR(128) NOT NULL,
    email        VARCHAR(255),
    linked_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT user_oauth_provider_chk CHECK (provider IN ('KAKAO','GOOGLE','NAVER')),
    CONSTRAINT user_oauth_provider_uk  UNIQUE (provider, external_id)
);
CREATE INDEX user_oauth_link_user_idx ON user_oauth_link (user_id);

-- =====================================================
-- 2. ENGAGEMENT 도메인 — Raid / Participation
-- =====================================================

CREATE TABLE engagement_raid (
    id              UUID        PRIMARY KEY,
    raid_type       VARCHAR(16) NOT NULL,
    creator_id      UUID        REFERENCES users(id),
    status          VARCHAR(16) NOT NULL,
    title           VARCHAR(120) NOT NULL,
    description     TEXT,
    location_name   VARCHAR(120),
    location_lat    DOUBLE PRECISION,
    location_lng    DOUBLE PRECISION,
    capacity        INTEGER     NOT NULL DEFAULT 30,
    scheduled_at    TIMESTAMPTZ NOT NULL,
    start_at        TIMESTAMPTZ,
    end_at          TIMESTAMPTZ,
    cancelled_at    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT raid_type_chk   CHECK (raid_type IN ('OFFICIAL','CITIZEN')),
    CONSTRAINT raid_status_chk CHECK (status    IN ('SCHEDULED','ACTIVE','COMPLETED','CANCELLED'))
);
CREATE INDEX engagement_raid_status_start_idx
    ON engagement_raid (status, start_at DESC);
CREATE INDEX engagement_raid_type_status_idx
    ON engagement_raid (raid_type, status, start_at);

CREATE TABLE engagement_participation (
    id                       UUID        PRIMARY KEY,
    raid_id                  UUID        NOT NULL REFERENCES engagement_raid(id),
    user_id                  UUID        NOT NULL REFERENCES users(id),
    actor_state_at_creation  VARCHAR(16) NOT NULL,
    status                   VARCHAR(16) NOT NULL,
    qr_token_used            VARCHAR(255),
    applied_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    verified_at              TIMESTAMPTZ,
    completed_at             TIMESTAMPTZ,
    cancelled_at             TIMESTAMPTZ,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT participation_state_chk
        CHECK (actor_state_at_creation IN ('GUEST','REGISTERED')),
    CONSTRAINT participation_status_chk
        CHECK (status IN ('APPLIED','VERIFIED','COMPLETED','CANCELLED')),
    CONSTRAINT participation_unique UNIQUE (raid_id, user_id)
);
CREATE INDEX participation_user_applied_idx
    ON engagement_participation (user_id, applied_at DESC);
CREATE INDEX participation_raid_status_idx
    ON engagement_participation (raid_id, status);

-- =====================================================
-- 3. ENGAGEMENT 도메인 — Turtle / Badge / Activity / Ranking
-- =====================================================

CREATE TABLE engagement_turtle (
    user_id          UUID        PRIMARY KEY REFERENCES users(id),
    level            INTEGER     NOT NULL DEFAULT 1,
    exp              INTEGER     NOT NULL DEFAULT 0,
    total_pickups    INTEGER     NOT NULL DEFAULT 0,
    total_points     INTEGER     NOT NULL DEFAULT 0,
    version          BIGINT      NOT NULL DEFAULT 0,  -- @Version Optimistic Lock
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE engagement_badge (
    id              UUID        PRIMARY KEY,
    code            VARCHAR(40) NOT NULL UNIQUE,
    title           VARCHAR(80) NOT NULL,
    description     VARCHAR(200),
    icon_url        VARCHAR(255),
    point_threshold INTEGER,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE engagement_user_badge (
    id          UUID        PRIMARY KEY,
    user_id     UUID        NOT NULL REFERENCES users(id),
    badge_id    UUID        NOT NULL REFERENCES engagement_badge(id),
    awarded_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT user_badge_uk UNIQUE (user_id, badge_id)
);
CREATE INDEX user_badge_user_idx ON engagement_user_badge (user_id);

CREATE TABLE engagement_activity_log (
    id                   UUID        PRIMARY KEY,
    user_id              UUID        NOT NULL REFERENCES users(id),
    activity_type        VARCHAR(40) NOT NULL,
    ref_id               UUID,
    earned_points        INTEGER     NOT NULL DEFAULT 0,
    point_policy_version VARCHAR(20),
    description          VARCHAR(255),
    occurred_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX activity_log_user_id_desc_idx
    ON engagement_activity_log (user_id, id DESC);  -- UUIDv7 cursor

CREATE TABLE engagement_ranking_weekly_snapshot (
    week_start  DATE        NOT NULL,
    user_id     UUID        NOT NULL REFERENCES users(id),
    rank        INTEGER     NOT NULL,
    points      INTEGER     NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (week_start, user_id)
);
CREATE INDEX ranking_weekly_points_idx
    ON engagement_ranking_weekly_snapshot (week_start, points DESC);

-- =====================================================
-- 4. ROBOT DEVICE 도메인
-- =====================================================

CREATE TABLE robot_device (
    id                UUID         PRIMARY KEY,
    robot_code        VARCHAR(40)  NOT NULL UNIQUE,
    serial_number     VARCHAR(64)  NOT NULL UNIQUE,
    name              VARCHAR(80)  NOT NULL,
    status            VARCHAR(16)  NOT NULL DEFAULT 'IDLE',
    battery_percent   INTEGER      DEFAULT 100,
    location_lat      DOUBLE PRECISION,
    location_lng      DOUBLE PRECISION,
    current_raid_id   UUID         REFERENCES engagement_raid(id),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT robot_status_chk CHECK (status IN ('IDLE','COLLECTING','MOVING','CHARGING','OFFLINE','ERROR'))
);
CREATE INDEX robot_status_updated_idx ON robot_device (status, updated_at DESC);
CREATE INDEX robot_current_raid_idx   ON robot_device (current_raid_id);

-- =====================================================
-- 5. ROBOT COLLECTION 도메인
-- =====================================================

CREATE TABLE robot_collection_event (
    id              UUID        PRIMARY KEY,
    robot_id        UUID        NOT NULL REFERENCES robot_device(id),
    raid_id         UUID        REFERENCES engagement_raid(id),
    trash_type      VARCHAR(40) NOT NULL,
    count           INTEGER     NOT NULL DEFAULT 1,
    collected_at    TIMESTAMPTZ NOT NULL,
    tile_id         VARCHAR(40) NOT NULL,
    collected_lat   DOUBLE PRECISION,
    collected_lng   DOUBLE PRECISION,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX collection_event_raid_collected_idx
    ON robot_collection_event (raid_id, collected_at DESC);
CREATE INDEX collection_event_tile_idx
    ON robot_collection_event (tile_id, collected_at DESC);

-- Heatmap aggregate (slippy XYZ tile + day + raid + trashType)
CREATE TABLE robot_collection_heatmap_tile (
    tile_id      VARCHAR(40) NOT NULL,
    tile_day     DATE        NOT NULL,
    raid_id      UUID,
    trash_type   VARCHAR(40) NOT NULL,
    tile_lat     DOUBLE PRECISION NOT NULL,
    tile_lng     DOUBLE PRECISION NOT NULL,
    count        INTEGER     NOT NULL DEFAULT 0,
    density      VARCHAR(8)  NOT NULL DEFAULT 'LOW',
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (tile_id, tile_day, raid_id, trash_type),
    CONSTRAINT heatmap_density_chk CHECK (density IN ('LOW','MEDIUM','HIGH'))
);
CREATE INDEX heatmap_raid_day_idx
    ON robot_collection_heatmap_tile (raid_id, tile_day);

-- =====================================================
-- 6. AUTH 도메인 — Refresh Token (선택, Redis 우선)
-- =====================================================
-- Redis가 주 저장소이지만, 감사 추적용으로 PG 백업 가능
CREATE TABLE auth_refresh_token_audit (
    id              UUID         PRIMARY KEY,
    family_id       UUID         NOT NULL,
    user_id         UUID         NOT NULL REFERENCES users(id),
    issued_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    used_at         TIMESTAMPTZ,
    revoked_at      TIMESTAMPTZ,
    reuse_detected  BOOLEAN      NOT NULL DEFAULT false,
    parent_jti      UUID
);
CREATE INDEX rt_audit_family_idx ON auth_refresh_token_audit (family_id, issued_at DESC);
CREATE INDEX rt_audit_user_idx   ON auth_refresh_token_audit (user_id, issued_at DESC);

-- =====================================================
-- 7. Trigger: updated_at 자동 갱신 (선택)
-- =====================================================
CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER users_updated_at
    BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER raid_updated_at
    BEFORE UPDATE ON engagement_raid
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER participation_updated_at
    BEFORE UPDATE ON engagement_participation
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER turtle_updated_at
    BEFORE UPDATE ON engagement_turtle
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER robot_device_updated_at
    BEFORE UPDATE ON robot_device
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER heatmap_updated_at
    BEFORE UPDATE ON robot_collection_heatmap_tile
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
