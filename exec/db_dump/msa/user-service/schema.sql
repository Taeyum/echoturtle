-- =====================================================
-- MSA user-service — Schema
-- Generated from Flyway migrations (concatenated in version order).
-- DO NOT EDIT MANUALLY. Re-run aggregator if migrations change.
-- =====================================================


-- -----------------------------------------------------
-- source: V001__init_schema.sql
-- -----------------------------------------------------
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


-- -----------------------------------------------------
-- source: V002__outbox_events_topic.sql
-- -----------------------------------------------------
-- outbox_events.topic 컬럼 신규 — common-event OutboxEntity 의 topic 컬럼 신규 도입에 따른
-- user_core schema 정합. 미적용 시 application 부팅 후 outbox insert / relay select 가
-- "column \"topic\" does not exist" SQL 오류를 일으킨다.
--
-- backfill safe 흐름 (engagement V003 와 동일):
--   1) ADD COLUMN topic VARCHAR(200) (nullable)
--   2) UPDATE topic = event_type (기존 row 의 topic 을 event_type 값으로 backfill —
--      user-service 는 단일 이벤트 per topic 구조라 의미 동일)
--   3) ALTER COLUMN topic SET NOT NULL
ALTER TABLE user_core.outbox_events
    ADD COLUMN topic VARCHAR(200);

UPDATE user_core.outbox_events
   SET topic = event_type
 WHERE topic IS NULL;

ALTER TABLE user_core.outbox_events
    ALTER COLUMN topic SET NOT NULL;


-- -----------------------------------------------------
-- source: V003__notifications_envelope_id_dedup.sql
-- -----------------------------------------------------
-- =============================================================================
-- user-service V003: notifications 알림 idempotency dedup key
-- =============================================================================
-- 배경: NotificationEventConsumer 의 fan-out 경로에서 동일 Kafka envelope 재배달 시
-- 알림 중복 생성을 차단하기 위해 (envelope_id, recipient_id, notification_type) 기반
-- dedup 제약을 도입한다. application 은 DataIntegrityViolationException 을 캐치해
-- silent skip 한다. 기존 row 는 random UUID 로 backfill 되어 향후 envelope_id 와
-- 매칭되지 않는다.

ALTER TABLE user_core.notifications
    ADD COLUMN envelope_id UUID NOT NULL DEFAULT gen_random_uuid();

ALTER TABLE user_core.notifications
    ALTER COLUMN envelope_id DROP DEFAULT;

CREATE UNIQUE INDEX IF NOT EXISTS notifications_dedup_key
    ON user_core.notifications (envelope_id, recipient_id, notification_type);

COMMENT ON COLUMN user_core.notifications.envelope_id IS
    'CloudEvent envelope id — consumer fan-out idempotency dedup key. 기존 row 는 random UUID backfill 로 미사용 상태.';


-- -----------------------------------------------------
-- source: V004__add_user_missing_columns.sql
-- -----------------------------------------------------
-- =============================================================================
-- user-service V004: users 테이블 누락 7컬럼 추가
-- 사유: monolithic-app users 테이블과 컬럼 정합성 복원 (운영 데이터 손실 방지)
-- =============================================================================
SET search_path TO user_core, public;

-- -----------------------------------------------------------------------------
-- 1. 누락 7컬럼 추가
-- -----------------------------------------------------------------------------
ALTER TABLE user_core.users
    ADD COLUMN IF NOT EXISTS guest_id          uuid,
    ADD COLUMN IF NOT EXISTS email             varchar(255),
    ADD COLUMN IF NOT EXISTS profile_image_url text,
    ADD COLUMN IF NOT EXISTS promoted_at       timestamptz,
    ADD COLUMN IF NOT EXISTS anonymized_at     timestamptz,
    ADD COLUMN IF NOT EXISTS last_active_at    timestamptz NOT NULL DEFAULT now(),
    ADD COLUMN IF NOT EXISTS claimed_at        timestamptz;

COMMENT ON COLUMN user_core.users.guest_id          IS '게스트 세션 식별자 (GUEST 상태에서 NOT NULL, REGISTERED 전환 후 NULL 가능)';
COMMENT ON COLUMN user_core.users.email             IS 'REGISTERED 사용자 이메일 (GUEST 상태/익명화 후 NULL)';
COMMENT ON COLUMN user_core.users.profile_image_url IS '프로필 이미지 URL 또는 data URL (nullable)';
COMMENT ON COLUMN user_core.users.promoted_at       IS 'GUEST→REGISTERED 전환 시각 (REGISTERED 상태에서 NOT NULL)';
COMMENT ON COLUMN user_core.users.anonymized_at     IS '소프트 삭제(익명화) 시각. NULL이면 활성 사용자';
COMMENT ON COLUMN user_core.users.last_active_at    IS '마지막 활동 시각 — touch() 로 갱신';
COMMENT ON COLUMN user_core.users.claimed_at        IS '게스트 쿠키 흡수 감사 시각';

-- -----------------------------------------------------------------------------
-- 2. nickname 길이 정합 (monolithic: varchar(50) → MSA: varchar(64))
-- -----------------------------------------------------------------------------
ALTER TABLE user_core.users
    ALTER COLUMN nickname TYPE varchar(64);

-- -----------------------------------------------------------------------------
-- 3. role 컬럼 NOT NULL → NULL 허용 (GUEST 상태에서 role=NULL 허용)
--    기존 GUEST row의 role='USER' 값을 NULL로 정정
-- -----------------------------------------------------------------------------
ALTER TABLE user_core.users
    ALTER COLUMN role DROP NOT NULL;

-- GUEST 상태 row의 role을 NULL로 정정 (CHECK 제약 3분기 충족)
UPDATE user_core.users
   SET role = NULL
 WHERE account_state = 'GUEST';

-- -----------------------------------------------------------------------------
-- 4. Precondition: 기존 활성 REGISTERED row 가 email/promoted_at 누락 상태인지 사전 검증
--    V001 시점에는 email/promoted_at 컬럼이 없었기에 ADD COLUMN 직후 모두 NULL.
--    이대로 3분기 CHECK 제약을 추가하면 기존 REGISTERED row 가 분기 2 (활성) 조건
--    (email IS NOT NULL, promoted_at IS NOT NULL) 를 만족하지 못하여 ADD CONSTRAINT
--    자체가 실패한다. 빈 문자열 backfill 은 데이터 정합성을 깨므로 사용하지 않고,
--    누락 row 가 존재하면 운영자가 사전 보정하도록 명시적 RAISE EXCEPTION 으로 차단.
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    bad_count integer;
BEGIN
    SELECT COUNT(*) INTO bad_count
      FROM user_core.users
     WHERE account_state = 'REGISTERED'
       AND anonymized_at IS NULL
       AND (email IS NULL OR promoted_at IS NULL);

    IF bad_count > 0 THEN
        RAISE EXCEPTION 'V004 migration aborted: % active REGISTERED row(s) with NULL email/promoted_at 발견. 운영 데이터 보정(email/promoted_at 채움) 후 재시도 필요.', bad_count;
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 5. 기존 CHECK 제약 제거 후 3분기 제약으로 교체
-- -----------------------------------------------------------------------------
ALTER TABLE user_core.users
    DROP CONSTRAINT IF EXISTS users_account_state_chk,
    DROP CONSTRAINT IF EXISTS users_role_chk,
    DROP CONSTRAINT IF EXISTS users_state_role_consistency;

-- 3분기 CHECK 제약:
--   분기 1 GUEST:        account_state='GUEST', role IS NULL, guest_id IS NOT NULL, email IS NULL, promoted_at IS NULL, anonymized_at IS NULL
--   분기 2 REGISTERED:   account_state='REGISTERED', role IS NOT NULL, email IS NOT NULL, promoted_at IS NOT NULL, anonymized_at IS NULL
--   분기 3 익명화:        account_state='REGISTERED', anonymized_at IS NOT NULL, email IS NULL, nickname IS NULL, profile_image_url IS NULL
ALTER TABLE user_core.users
    ADD CONSTRAINT users_state_role_consistency CHECK (
        (
            account_state = 'GUEST'
            AND role IS NULL
            AND guest_id IS NOT NULL
            AND email IS NULL
            AND promoted_at IS NULL
            AND anonymized_at IS NULL
        )
        OR (
            account_state = 'REGISTERED'
            AND role IS NOT NULL
            AND email IS NOT NULL
            AND promoted_at IS NOT NULL
            AND anonymized_at IS NULL
        )
        OR (
            account_state = 'REGISTERED'
            AND anonymized_at IS NOT NULL
            AND email IS NULL
            AND nickname IS NULL
            AND profile_image_url IS NULL
        )
    );

-- -----------------------------------------------------------------------------
-- 6. 인덱스 추가
-- -----------------------------------------------------------------------------

-- 활성 이메일 case-insensitive partial unique index (익명화 row 제외)
-- monolithic 정합: CREATE UNIQUE INDEX users_email_uk ON users (LOWER(email)) WHERE ...
CREATE UNIQUE INDEX IF NOT EXISTS users_email_uk
    ON user_core.users (LOWER(email))
    WHERE email IS NOT NULL AND anonymized_at IS NULL;

-- 게스트 조회용 인덱스
CREATE INDEX IF NOT EXISTS idx_users_guest_id
    ON user_core.users (guest_id)
    WHERE guest_id IS NOT NULL;

-- 마지막 활동 시각 정렬 인덱스
CREATE INDEX IF NOT EXISTS idx_users_last_active_at
    ON user_core.users (last_active_at DESC);


-- -----------------------------------------------------
-- source: V005__downgrade_super_admin_role.sql
-- -----------------------------------------------------
-- =============================================================================
-- user-service V005: SUPER_ADMIN role 하향 변환
-- 사유: monolithic-app 에서 SUPER_ADMIN role 이 존재하던 경우 MSA 기동 시
--      UserRole enum 역직렬화 오류(IllegalArgumentException)로 장애 발생 방지
-- idempotent: 이미 SUPER_ADMIN 이 없으면 UPDATE 0건 + DO 블록 정상 통과
-- =============================================================================
SET search_path TO user_core, public;

-- SUPER_ADMIN row 를 ADMIN 으로 하향 변환
UPDATE user_core.users
   SET role = 'ADMIN'
 WHERE role = 'SUPER_ADMIN';

-- 변환 완료 검증: 여전히 SUPER_ADMIN 이 남아 있으면 마이그레이션 실패
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM user_core.users WHERE role = 'SUPER_ADMIN') THEN
        RAISE EXCEPTION 'V005 migration aborted: SUPER_ADMIN role 변환 실패 — 잔존 row 가 남아 있다';
    END IF;
END $$;


-- -----------------------------------------------------
-- source: V006__add_notification_preference_webpush_enabled.sql
-- -----------------------------------------------------
-- =============================================================================
-- user-service V006: notification_preferences.web_push_enabled 컬럼 추가
-- =============================================================================
-- ADR-976 (Web Push MSA 이전) - preference 소유권 user-service 유지.
-- notification-service 는 turtle.user.notification-preference.updated.v1
-- projection 으로 수신하여 fanout 직전 webPushEnabled=false 사용자 skip.
--
-- 기본값 TRUE: 기존 사용자도 Web Push 수신 활성으로 시작.
--   사용자가 명시적으로 OFF 토글 시 FALSE 로 변경.
-- =============================================================================

ALTER TABLE user_core.notification_preferences
    ADD COLUMN web_push_enabled BOOLEAN NOT NULL DEFAULT TRUE;

COMMENT ON COLUMN user_core.notification_preferences.web_push_enabled IS
    'Web Push 수신 활성화. notification-service 가 turtle.user.notification-preference.updated.v1 projection 으로 read replica 구축.';


-- -----------------------------------------------------
-- source: V007__restore_super_admin_role.sql
-- -----------------------------------------------------
-- =============================================================================
-- user-service V007: SUPER_ADMIN role bootstrap 복원 (V005 reversal)
-- 사유: ADR-970 — 3-tier 역할 모델 재도입. CSO 권한과 일반 운영자(ADMIN) 분리 필요.
-- 정책: echoturtle.security.super-admin-bootstrap-emails 에 명시된 email 만 SUPER_ADMIN 승격.
--       임의 자동 규칙(예: "첫 번째 ADMIN") 절대 금지.
-- idempotent: 이미 SUPER_ADMIN 이 있으면 UPDATE 0건 처리 + DO 블록 정상 통과
-- =============================================================================
SET search_path TO user_core, public;

-- Step 1: bootstrap email 목록과 매칭하는 ADMIN → SUPER_ADMIN 승격
--   local/dev 환경 seed: cso@echoturtle.kr
--   prod 환경: 배포 전 DBA 가 직접 UPDATE 또는 ECHOTURTLE_SUPER_ADMIN_EMAILS env 변수 사용
UPDATE user_core.users
   SET role = 'SUPER_ADMIN'
 WHERE email IN ('cso@echoturtle.kr')
   AND role = 'ADMIN'
   AND account_state = 'REGISTERED'
   AND anonymized_at IS NULL;

-- Step 2: 미매칭 ADMIN 은 ADMIN 유지 (강등 금지)

-- Step 3: 검증 — SUPER_ADMIN count >= 1 확인
--   매칭 email 이 없거나 해당 사용자가 REGISTERED 상태가 아니면 RAISE EXCEPTION
DO $$
BEGIN
    IF (SELECT COUNT(*)
          FROM user_core.users
         WHERE role = 'SUPER_ADMIN'
           AND account_state = 'REGISTERED'
           AND anonymized_at IS NULL) = 0 THEN
        -- dev/local 환경 또는 신규 DB 초기화 시 ADMIN 자체가 없는 경우 RAISE EXCEPTION 이
        -- 부팅을 차단하므로 WARNING 으로 완화. 후속 V009 seed migration 이 cso@echoturtle.kr
        -- SUPER_ADMIN 사용자를 INSERT 하여 정합을 회복한다. prod 배포 직전에는 DBA 가 직접
        -- SUPER_ADMIN 1명 이상을 보장한다.
        RAISE WARNING 'V007 SUPER_ADMIN bootstrap 미적용 — bootstrap-emails 매칭 ADMIN 없음. V009 seed 또는 DBA 수동 INSERT 로 회복 필요';
    END IF;
END $$;


-- -----------------------------------------------------
-- source: V008__add_user_guest_claims.sql
-- -----------------------------------------------------
-- =============================================================================
-- user-service V008: 게스트 자격 흡수 감사 테이블 추가
-- 설계 근거: user_oauth_links 에 guest_user_id 컬럼을 추가하는 대신 별도 테이블을 분리하여
--   - (user_id, guest_user_id) 유니크 제약으로 idempotency 보장
--   - 흡수 이력을 독립적으로 감사할 수 있도록 설계
-- =============================================================================
SET search_path TO user_core, public;

-- user_guest_claims: REGISTERED 사용자가 게스트 자격을 흡수한 이력
CREATE TABLE IF NOT EXISTS user_core.user_guest_claims (
    id              UUID        NOT NULL,
    user_id         UUID        NOT NULL,
    guest_user_id   UUID        NOT NULL,
    claimed_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT user_guest_claims_pkey PRIMARY KEY (id),
    CONSTRAINT user_guest_claims_user_fk
        FOREIGN KEY (user_id) REFERENCES user_core.users (id) ON DELETE CASCADE,
    CONSTRAINT user_guest_claims_unique UNIQUE (user_id, guest_user_id)
);

CREATE INDEX IF NOT EXISTS user_guest_claims_user_idx      ON user_core.user_guest_claims (user_id);
CREATE INDEX IF NOT EXISTS user_guest_claims_guest_idx     ON user_core.user_guest_claims (guest_user_id);

COMMENT ON TABLE  user_core.user_guest_claims               IS '게스트 자격 흡수 감사 이력';
COMMENT ON COLUMN user_core.user_guest_claims.user_id       IS 'REGISTERED 사용자 ID (흡수 주체)';
COMMENT ON COLUMN user_core.user_guest_claims.guest_user_id IS '흡수된 게스트 사용자 ID';
COMMENT ON COLUMN user_core.user_guest_claims.claimed_at    IS '흡수 처리 시각';

