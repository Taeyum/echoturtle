-- =====================================================
-- Echo Turtle Monolithic — Schema
-- Generated from Flyway migrations (concatenated in version order).
-- DO NOT EDIT MANUALLY. Re-run aggregator if migrations change.
-- =====================================================


-- -----------------------------------------------------
-- source: V1__init_schema.sql
-- -----------------------------------------------------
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


-- -----------------------------------------------------
-- source: V2__add_unique_qr_token.sql
-- -----------------------------------------------------
-- =====================================================
-- V1:99 engagement_participation 의 qr_token_used VARCHAR(255) NULLABLE 컬럼에 대한 부분 유니크 인덱스
-- V2 QR 토큰 재사용 방지 부분 유니크 인덱스
--
-- qr_token_used는 QR 인증 완료 시에만 값이 기록된다.
-- NULL(미인증 참여)은 유니크 제약 대상에서 제외하여
-- 복수의 미인증 참여가 동시에 존재할 수 있도록 허용한다.
-- 비-NULL 값에 대해서만 유일성을 보장하는 PostgreSQL 부분 유니크 인덱스를 사용한다.
--
-- IF NOT EXISTS: 재실행(재배포) 시 오류 없이 멱등 동작한다.
--
-- 🟡 주의 (FU-022 / Issue #28):
--   원본 설계는 `CREATE UNIQUE INDEX CONCURRENTLY`였으나 Hibernate schema validation이 만든
--   idle-in-transaction connection과 PostgreSQL virtualxid ShareLock 경합으로 `./gradlew bootRun`
--   dev 기동이 무한 대기하는 문제 발생. MVP 단계에서 빈 테이블 기준 락 영향이 없으므로 CONCURRENTLY를
--   제거하여 즉시 완료되도록 한다.
--
--   📌 운영 재배포 전에는 반드시 V3로 `DROP INDEX ... ; CREATE UNIQUE INDEX CONCURRENTLY ...`
--   형태로 복원하여 테이블 잠금 없이 재생성하도록 한다 (FU 후속).
-- =====================================================

CREATE UNIQUE INDEX IF NOT EXISTS uq_engagement_participation_qr_token_used
    ON engagement_participation (qr_token_used)
    WHERE qr_token_used IS NOT NULL;


-- -----------------------------------------------------
-- source: V4__add_user_claimed_at.sql
-- -----------------------------------------------------
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS claimed_at TIMESTAMPTZ NULL;

COMMENT ON COLUMN users.claimed_at IS 'Guest session claim audit timestamp';


-- -----------------------------------------------------
-- source: V5__rename_users_display_name_to_nickname.sql
-- -----------------------------------------------------
-- =====================================================
-- V5: users.display_name 컬럼을 nickname 으로 rename
-- ADR-5 (db-column-displayname-to-nickname-rename) ACCEPTED Option A 적용
-- =====================================================

-- 1. 컬럼 rename
ALTER TABLE users RENAME COLUMN display_name TO nickname;

-- 2. users_state_role_consistency CHECK 제약 재생성
--    (익명화 분기에서 display_name IS NULL → nickname IS NULL 로 갱신 필요)
ALTER TABLE users DROP CONSTRAINT users_state_role_consistency;

ALTER TABLE users ADD CONSTRAINT users_state_role_consistency CHECK (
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
        AND nickname IS NULL
        AND guest_id IS NULL)
);


-- -----------------------------------------------------
-- source: V6__create_notification_preferences.sql
-- -----------------------------------------------------
-- =====================================================
-- V6: notification_preferences
-- =====================================================
CREATE TABLE notification_preferences (
    user_id              UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    raid_start_enabled    BOOLEAN NOT NULL DEFAULT TRUE,
    points_earned_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    raid_end_enabled      BOOLEAN NOT NULL DEFAULT TRUE,
    web_push_enabled      BOOLEAN NOT NULL DEFAULT FALSE,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE notification_preferences IS
  'User notification preferences (1:1 with users). web_push_enabled is OS push usage flag, independent of in-app event toggles.';


-- -----------------------------------------------------
-- source: V7__create_notifications.sql
-- -----------------------------------------------------
-- =====================================================
-- V7: notifications
-- =====================================================
CREATE TABLE notifications (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type        VARCHAR(32) NOT NULL,
    title       TEXT NOT NULL,
    body        TEXT NOT NULL,
    link_url    TEXT,
    payload     JSONB NOT NULL,
    dedup_key   TEXT,
    read_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT notifications_payload_v_present CHECK (payload ? 'v')
);

COMMENT ON TABLE notifications IS
  'Notification persistent inbox. dedup_key partial unique enables idempotent producer.';
COMMENT ON COLUMN notifications.payload IS 'JSON payload; must carry the version key v (enforced by check constraint).';

CREATE UNIQUE INDEX notifications_user_dedup_key_uq
    ON notifications (user_id, dedup_key)
    WHERE dedup_key IS NOT NULL;

CREATE INDEX notifications_user_cursor_idx
    ON notifications (user_id, created_at DESC, id DESC);

CREATE INDEX notifications_user_unread_cursor_idx
    ON notifications (user_id, created_at DESC, id DESC)
    WHERE read_at IS NULL;


-- -----------------------------------------------------
-- source: V8__add_active_qr_session_to_raid.sql
-- -----------------------------------------------------
ALTER TABLE engagement_raid
    ADD COLUMN active_qr_token VARCHAR(255),
    ADD COLUMN active_qr_issued_at TIMESTAMPTZ;

CREATE UNIQUE INDEX uq_engagement_raid_active_qr_token
    ON engagement_raid (active_qr_token)
    WHERE active_qr_token IS NOT NULL;


-- -----------------------------------------------------
-- source: V9__add_notification_preference_fields.sql
-- -----------------------------------------------------
ALTER TABLE notification_preferences
    ADD COLUMN raid_cancelled_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN participation_approved_enabled BOOLEAN NOT NULL DEFAULT TRUE;


-- -----------------------------------------------------
-- source: V10__remove_raid_manager_role.sql
-- -----------------------------------------------------
-- =====================================================
-- V10: RAID_MANAGER 역할 강등 및 CHECK 제약 재정의
--
-- 배경: RAID_MANAGER 역할을 도메인에서 제거한다.
--   - 기존 RAID_MANAGER row를 USER로 강등
--   - users_role_chk CHECK 제약에서 RAID_MANAGER 제거
-- 대상 제약: users_role_chk (users 테이블)
-- =====================================================

-- 1. 기존 RAID_MANAGER row를 USER로 강등
UPDATE users
SET role = 'USER'
WHERE role = 'RAID_MANAGER';

-- 2. 기존 CHECK 제약 제거
ALTER TABLE users
    DROP CONSTRAINT users_role_chk;

-- 3. RAID_MANAGER를 제외한 새 CHECK 제약 추가
ALTER TABLE users
    ADD CONSTRAINT users_role_chk
        CHECK (role IS NULL OR role IN ('USER', 'ADMIN', 'SUPER_ADMIN'));


-- -----------------------------------------------------
-- source: V11__add_activity_log_dedup_key.sql
-- -----------------------------------------------------
ALTER TABLE engagement_activity_log
    ADD COLUMN dedup_key VARCHAR(255);

CREATE UNIQUE INDEX uq_engagement_activity_log_dedup_key
    ON engagement_activity_log (dedup_key)
    WHERE dedup_key IS NOT NULL;


-- -----------------------------------------------------
-- source: V12__rename_ranking_snapshot_to_cumulative.sql
-- -----------------------------------------------------
ALTER TABLE engagement_ranking_weekly_snapshot
    RENAME TO engagement_cumulative_ranking_snapshot;

ALTER TABLE engagement_cumulative_ranking_snapshot
    RENAME COLUMN week_start TO snapshot_date;

ALTER INDEX ranking_weekly_points_idx
    RENAME TO cumulative_ranking_snapshot_points_idx;


-- -----------------------------------------------------
-- source: V23__secure_active_qr_session.sql
-- -----------------------------------------------------
DROP INDEX IF EXISTS uq_engagement_raid_active_qr_token;

ALTER TABLE engagement_raid
    RENAME COLUMN active_qr_token TO active_qr_token_hash;

ALTER TABLE engagement_raid
    ALTER COLUMN active_qr_token_hash TYPE VARCHAR(64),
    ADD COLUMN active_qr_expires_at TIMESTAMPTZ;

UPDATE engagement_raid
SET active_qr_token_hash = NULL,
    active_qr_issued_at = NULL,
    active_qr_expires_at = NULL
WHERE active_qr_token_hash IS NOT NULL;

CREATE UNIQUE INDEX uq_engagement_raid_active_qr_token_hash
    ON engagement_raid (active_qr_token_hash)
    WHERE active_qr_token_hash IS NOT NULL;


-- -----------------------------------------------------
-- source: V24__drop_qr_token_used_unique.sql
-- -----------------------------------------------------
-- =====================================================
-- V13: qr_token_used 전역 unique 강등
--
-- active QR 세션은 여러 참여자가 같은 QR로 각각 인증할 수 있어야 한다.
-- V2의 partial UNIQUE INDEX는 이 모델과 충돌하므로 제거한다.
-- qr_token_used 컬럼은 감사 용도로 유지하되 raw 토큰이 아닌 해시 값을 저장한다.
-- =====================================================

DROP INDEX IF EXISTS uq_engagement_participation_qr_token_used;


-- -----------------------------------------------------
-- source: V25__shedlock_table.sql
-- -----------------------------------------------------
-- =====================================================
-- V15: ShedLock 분산락 테이블
--
-- k3s 멀티 파드 환경에서 @Scheduled cron이 단일 파드에서만 실행되도록 한다.
-- shedlock-provider-jdbc-template 5.x 표준 스키마 (PostgreSQL).
-- =====================================================

CREATE TABLE shedlock (
    name        VARCHAR(64)              NOT NULL,
    lock_until  TIMESTAMP WITH TIME ZONE NOT NULL,
    locked_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    locked_by   VARCHAR(255)             NOT NULL,
    PRIMARY KEY (name)
);


-- -----------------------------------------------------
-- source: V26__add_profile_image_url_to_users.sql
-- -----------------------------------------------------
ALTER TABLE users
    ADD COLUMN profile_image_url text;


-- -----------------------------------------------------
-- source: V27__add_iot_tables.sql
-- -----------------------------------------------------
-- =====================================================
-- V27 IoT MQTT 도메인 테이블 추가
-- - MongoDB(이벤트 원본) + PostgreSQL(도메인 상태) 이중 저장 전략
-- - sensor dedup — trash_id UNIQUE constraint
-- - 모든 PK: UUIDv7 (애플리케이션에서 발급)
-- - FK 없음 — 현재 모놀리식 단계 단순화
-- =====================================================

-- =====================================================
-- 1. 쓰레기 검출 도메인 상태 테이블
-- =====================================================

CREATE TABLE trash_detection (
    id                  UUID         PRIMARY KEY,
    trash_id            VARCHAR(64)  NOT NULL,
    device_id           VARCHAR(32)  NOT NULL,
    class_id            INT          NOT NULL,
    class_name          VARCHAR(64)  NOT NULL,
    position_frame_id   VARCHAR(32)  NOT NULL,
    position_x          DOUBLE PRECISION NOT NULL,
    position_y          DOUBLE PRECISION NOT NULL,
    position_z          DOUBLE PRECISION NOT NULL,
    size_dx             DOUBLE PRECISION,
    size_dy             DOUBLE PRECISION,
    size_dz             DOUBLE PRECISION,
    confidence          NUMERIC(4, 3) NOT NULL,
    detection_status    VARCHAR(32)  NOT NULL,
    assigned_robot      VARCHAR(32),
    observed_at         TIMESTAMPTZ  NOT NULL,
    received_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT trash_detection_status_chk
        CHECK (detection_status IN ('DETECTED', 'TRACKED', 'LOST')),
    CONSTRAINT trash_detection_confidence_chk
        CHECK (confidence >= 0 AND confidence <= 1)
);

-- sensor dedup — at-least-once 중복 수신 차단
-- composite (device_id, trash_id) UNIQUE — payload trash_id 가 device-local sequence 인 경우를 허용
-- 다중 Jetson 환경에서 같은 날짜/sequence 충돌 방지. global ID 가 필요하면 firmware 측이 device prefix 부여
ALTER TABLE trash_detection
    ADD CONSTRAINT uq_trash_detection_device_trash_id UNIQUE (device_id, trash_id);

-- 쓰레기 상태·시각 기준 조회 최적화
CREATE INDEX idx_trash_detection_status_observed
    ON trash_detection (detection_status, observed_at DESC);

CREATE INDEX idx_trash_detection_device_observed
    ON trash_detection (device_id, observed_at DESC);

-- =====================================================
-- 2. 로봇 위치 최신 상태 테이블 (1 row per device)
-- =====================================================

CREATE TABLE robot_position (
    id          UUID         PRIMARY KEY,
    device_id   VARCHAR(32)  NOT NULL,
    frame_id    VARCHAR(32)  NOT NULL,
    x           DOUBLE PRECISION NOT NULL,
    y           DOUBLE PRECISION NOT NULL,
    z           DOUBLE PRECISION NOT NULL,
    yaw         DOUBLE PRECISION,
    observed_at TIMESTAMPTZ  NOT NULL,
    received_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- device_id 는 1 row per device UPSERT 기준키
CREATE UNIQUE INDEX uq_robot_position_device_id
    ON robot_position (device_id);

CREATE INDEX idx_robot_position_device_observed
    ON robot_position (device_id, observed_at DESC);

-- =====================================================
-- 3. 로봇 상태 최신 테이블 (1 row per device)
-- =====================================================

CREATE TABLE robot_status (
    id                UUID         PRIMARY KEY,
    device_id         VARCHAR(32)  NOT NULL,
    robot_state       VARCHAR(32)  NOT NULL,
    battery_pct       INT,
    reason            TEXT,
    observed_at       TIMESTAMPTZ  NOT NULL,
    received_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    status_ordered_at TIMESTAMPTZ  NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    -- RobotStatus state enum (LWT 포함)
    CONSTRAINT robot_status_state_chk
        CHECK (robot_state IN ('IDLE','MOVING','COLLECTING','CHARGING','ERROR','DISCONNECTED')),
    CONSTRAINT robot_status_battery_chk
        CHECK (battery_pct IS NULL OR (battery_pct >= 0 AND battery_pct <= 100))
);

-- device_id 는 1 row per device UPSERT 기준키
CREATE UNIQUE INDEX uq_robot_status_device_id
    ON robot_status (device_id);

CREATE INDEX idx_robot_status_device_observed
    ON robot_status (device_id, observed_at DESC);


-- -----------------------------------------------------
-- source: V28__add_robot_command_ack.sql
-- -----------------------------------------------------
-- =====================================================
-- V28 robot_command_ack — append-only ack dedup 테이블
-- - command_id UNIQUE 제약으로 중복 ack 차단 (ON CONFLICT DO NOTHING)
-- - 모든 PK: UUIDv7 (애플리케이션에서 발급)
-- - FK 없음 — 현재 모놀리식 단계 단순화
-- =====================================================

CREATE TABLE robot_command_ack (
    id          UUID         PRIMARY KEY,
    command_id  UUID         NOT NULL,
    device_id   VARCHAR(32)  NOT NULL,
    robot_id    UUID,
    result      VARCHAR(16)  NOT NULL,
    reason      TEXT,
    observed_at TIMESTAMPTZ  NOT NULL,
    received_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT robot_command_ack_result_chk
        CHECK (result IN ('ACK','NACK','TIMEOUT'))
);

-- command_id UNIQUE — at-least-once 중복 수신 차단 (dedup key)
CREATE UNIQUE INDEX uq_robot_command_ack_command_id
    ON robot_command_ack (command_id);

-- device_id + 최신 ack 조회 최적화
CREATE INDEX idx_robot_command_ack_device_observed
    ON robot_command_ack (device_id, observed_at DESC);


-- -----------------------------------------------------
-- source: V29__create_notification_push_subscriptions.sql
-- -----------------------------------------------------
-- V29__create_notification_push_subscriptions.sql
-- Web Push 구독 정보 테이블 생성
-- endpoint / p256dh / auth 는 capability credential — 운영 dump 시 masking 필수

CREATE TABLE notification_push_subscriptions
(
    id            UUID        NOT NULL,
    user_id       UUID        NOT NULL,
    endpoint      TEXT        NOT NULL,
    p256dh        TEXT        NOT NULL,
    auth          TEXT        NOT NULL,
    expires_at    TIMESTAMPTZ NULL,
    failure_count INTEGER     NOT NULL DEFAULT 0,
    last_failed_at TIMESTAMPTZ NULL,
    disabled_at   TIMESTAMPTZ NULL,
    version       BIGINT      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ NOT NULL,
    updated_at    TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_push_subs PRIMARY KEY (id),
    CONSTRAINT fk_push_subs_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_push_sub_failure_count_nonneg CHECK (failure_count >= 0)
);

-- endpoint 기준 upsert conflict target
CREATE UNIQUE INDEX uq_push_sub_endpoint
    ON notification_push_subscriptions (endpoint);

-- fan-out 시 user_id + active 조건 조회 (partial index)
CREATE INDEX idx_push_sub_user_active
    ON notification_push_subscriptions (user_id)
    WHERE disabled_at IS NULL;

-- 만료 cleanup batch 용 (partial index)
CREATE INDEX idx_push_sub_expires_at
    ON notification_push_subscriptions (expires_at)
    WHERE expires_at IS NOT NULL AND disabled_at IS NULL;

COMMENT ON TABLE notification_push_subscriptions IS
    'Web Push 구독 정보 (RFC 8030 endpoint + RFC 8291 keys). endpoint/p256dh/auth 는 capability credential — log/dump masking 대상.';
COMMENT ON COLUMN notification_push_subscriptions.endpoint IS
    'Push service capability URL. RFC 8030 §2 unique. CAPABILITY CREDENTIAL — 운영 dump 시 masking 필수.';
COMMENT ON COLUMN notification_push_subscriptions.p256dh IS
    'Subscription public key (base64url) — RFC 8291 §2. CAPABILITY CREDENTIAL — masking 대상.';
COMMENT ON COLUMN notification_push_subscriptions.auth IS
    'Subscription auth secret (base64url) — RFC 8291 §3. CAPABILITY CREDENTIAL — masking 대상.';
COMMENT ON COLUMN notification_push_subscriptions.expires_at IS
    'PushSubscription.expirationTime 변환 결과 (epoch ms → TIMESTAMPTZ).';
COMMENT ON COLUMN notification_push_subscriptions.failure_count IS
    '연속 발송 실패 누적 카운트. 임계치 도달 시 자동 disable.';
COMMENT ON COLUMN notification_push_subscriptions.disabled_at IS
    'Soft delete / 자동 비활성 timestamp. NULL = active.';


-- -----------------------------------------------------
-- source: V30__add_raid_id_to_trash_detection.sql
-- -----------------------------------------------------
-- =====================================================
-- V30 trash_detection 의 raid 단위 그룹화 지원
-- - raid_id 컬럼 추가 (nullable) — MQTT 수신 시점에 RobotDevice.currentRaidId 를 attach
-- - (raid_id, class_id) 복합 인덱스 — record detail 응답의 9 종 raw aggregate 쿼리 최적화
-- - FK 없음 — 모놀리식 단계 단순화 (V27 와 동일 정책)
-- =====================================================

ALTER TABLE trash_detection
    ADD COLUMN raid_id UUID NULL;

CREATE INDEX idx_trash_detection_raid_class
    ON trash_detection (raid_id, class_id);


-- -----------------------------------------------------
-- source: V31__trash_detection_raid_id_id_index.sql
-- -----------------------------------------------------
-- =====================================================
-- V31 trash_detection replay 쿼리 복합 인덱스
-- - (raid_id, id) 복합 인덱스 — Last-Event-ID replay 쿼리 최적화
--   (raidId = ? AND id > ? AND detection_status <> 'LOST' ORDER BY id ASC LIMIT 100)
-- =====================================================

CREATE INDEX IF NOT EXISTS idx_trash_detection_raid_id_id
    ON trash_detection (raid_id, id);


-- -----------------------------------------------------
-- source: V32__add_image_url_to_trash_detection.sql
-- -----------------------------------------------------
-- V32 실시간 쓰레기 감지 이미지 URL 저장
-- Jetson/IoT 감지 payload가 제공하는 이미지 URL을 사용자 업로드 사진과 분리해서 보관한다.

ALTER TABLE trash_detection
    ADD COLUMN IF NOT EXISTS image_url TEXT;

CREATE INDEX IF NOT EXISTS idx_trash_detection_raid_class_image
    ON trash_detection (raid_id, class_id, observed_at DESC)
    WHERE image_url IS NOT NULL;


-- -----------------------------------------------------
-- source: V33__raid_trash_summary.sql
-- -----------------------------------------------------
-- =====================================================
-- V33 레이드별 쓰레기 유형 집계 projection 테이블
-- - CollectionRecordedEvent AFTER_COMMIT 리스너가 UPSERT로 증분
-- - GET /api/v1/raids/{raidId}/trash-summary 응답 소스
-- =====================================================

CREATE TABLE raid_trash_summary (
    raid_id    UUID        NOT NULL,
    trash_type TEXT        NOT NULL,
    count      INT         NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_raid_trash_summary PRIMARY KEY (raid_id, trash_type),
    CONSTRAINT chk_raid_trash_summary_trash_type
        CHECK (trash_type IN ('PLASTIC', 'METAL', 'PAPER', 'GLASS', 'ORGANIC', 'OTHER'))
);

CREATE INDEX raid_trash_summary_raid_idx ON raid_trash_summary (raid_id);

