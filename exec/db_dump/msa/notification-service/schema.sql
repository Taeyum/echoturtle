-- =====================================================
-- MSA notification-service — Schema
-- Generated from Flyway migrations (concatenated in version order).
-- DO NOT EDIT MANUALLY. Re-run aggregator if migrations change.
-- =====================================================


-- -----------------------------------------------------
-- source: V001__create_push_subscriptions.sql
-- -----------------------------------------------------
-- V001__create_push_subscriptions.sql
-- notification_core 스키마에 Web Push 구독 정보 테이블을 생성한다.
-- endpoint / p256dh / auth 는 capability credential — 운영 dump 시 masking 필수.
-- MSA 분리 원칙: cross-service FK(users.id) 를 갖지 않는다.
--   user 탈퇴 연동은 user.deleted Kafka 이벤트 consumer / nightly cleanup 으로 처리한다.

CREATE TABLE notification_core.notification_push_subscriptions
(
    id             UUID        NOT NULL,
    user_id        UUID        NOT NULL,
    endpoint       TEXT        NOT NULL,
    p256dh         TEXT        NOT NULL,
    auth           TEXT        NOT NULL,
    expires_at     TIMESTAMPTZ NULL,
    failure_count  INTEGER     NOT NULL DEFAULT 0,
    last_failed_at TIMESTAMPTZ NULL,
    disabled_at    TIMESTAMPTZ NULL,
    version        INTEGER     NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL,
    updated_at     TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_push_subs PRIMARY KEY (id),
    CONSTRAINT chk_push_sub_failure_count_nonneg CHECK (failure_count >= 0)
);

-- endpoint 기준 upsert conflict target
CREATE UNIQUE INDEX uq_push_sub_endpoint
    ON notification_core.notification_push_subscriptions (endpoint);

-- fan-out 시 user_id + active 조건 조회용 partial index
CREATE INDEX idx_push_sub_user_active
    ON notification_core.notification_push_subscriptions (user_id)
    WHERE disabled_at IS NULL;

-- active row 기준 endpoint 중복 방지 partial index
CREATE INDEX idx_push_sub_active_endpoint
    ON notification_core.notification_push_subscriptions (endpoint)
    WHERE disabled_at IS NULL;

COMMENT ON TABLE notification_core.notification_push_subscriptions IS
    'Web Push 구독 정보 (RFC 8030 endpoint + RFC 8291 keys). endpoint/p256dh/auth 는 capability credential — log/dump masking 대상.';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.id IS
    '구독 ID (UUIDv7).';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.user_id IS
    '구독 소유 사용자 ID. MSA 분리로 FK 없음 — user.deleted 이벤트로 연동.';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.endpoint IS
    'Push service capability URL. RFC 8030 §2 unique. CAPABILITY CREDENTIAL — 운영 dump 시 masking 필수.';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.p256dh IS
    'Subscription public key (base64url) — RFC 8291 §2. CAPABILITY CREDENTIAL — masking 대상.';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.auth IS
    'Subscription auth secret (base64url) — RFC 8291 §3. CAPABILITY CREDENTIAL — masking 대상.';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.expires_at IS
    'PushSubscription.expirationTime 변환 결과 (epoch ms → TIMESTAMPTZ). NULL 이면 만료 없음.';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.failure_count IS
    '연속 발송 실패 누적 카운트. 임계치 도달 시 자동 disable.';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.last_failed_at IS
    '가장 최근 발송 실패 시각.';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.disabled_at IS
    'Soft delete / 자동 비활성 timestamp. NULL = active.';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.version IS
    'Optimistic lock 버전.';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.created_at IS
    '최초 등록 시각.';
COMMENT ON COLUMN notification_core.notification_push_subscriptions.updated_at IS
    '최종 변경 시각.';


-- -----------------------------------------------------
-- source: V002__create_notifications.sql
-- -----------------------------------------------------
-- V002__create_notifications.sql
-- notification_core 스키마에 발송 알림 이력 테이블을 생성한다.
-- payload 는 JSONB 이며, 'v' 키를 반드시 포함해야 한다 (스키마 버저닝).
-- MSA 분리 원칙: cross-service FK 를 갖지 않는다.
--   user 탈퇴 연동은 user.deleted Kafka 이벤트 consumer / nightly cleanup 으로 처리한다.

CREATE TABLE notification_core.notifications
(
    id          UUID        NOT NULL,
    user_id     UUID        NOT NULL,
    type        TEXT        NOT NULL,
    title       TEXT        NOT NULL,
    body        TEXT        NOT NULL,
    link_url    TEXT        NULL,
    payload     JSONB       NOT NULL DEFAULT '{"v":1}',
    dedup_key   TEXT        NOT NULL,
    is_read     BOOLEAN     NOT NULL DEFAULT FALSE,
    read_at     TIMESTAMPTZ NULL,
    version     INTEGER     NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_notifications PRIMARY KEY (id),
    CONSTRAINT chk_notifications_payload_v CHECK (payload ? 'v')
);

-- dedup_key 기준 중복 발송 방지 unique index
CREATE UNIQUE INDEX uq_notification_dedup_key
    ON notification_core.notifications (dedup_key);

-- fan-out 시 user_id + is_read 조건 조회용 index
CREATE INDEX idx_notification_user_unread
    ON notification_core.notifications (user_id, created_at DESC)
    WHERE is_read = FALSE;

-- user_id 전체 알림 이력 조회용 index
CREATE INDEX idx_notification_user_created
    ON notification_core.notifications (user_id, created_at DESC);

COMMENT ON TABLE notification_core.notifications IS
    '사용자에게 발송된 알림 이력. dedup_key 기준 중복 발송을 방지한다.';
COMMENT ON COLUMN notification_core.notifications.id IS
    '알림 ID (UUIDv7).';
COMMENT ON COLUMN notification_core.notifications.user_id IS
    '수신 사용자 ID. MSA 분리로 FK 없음 — user.deleted 이벤트로 연동.';
COMMENT ON COLUMN notification_core.notifications.type IS
    '알림 유형 코드. NotificationType enum 값과 대응.';
COMMENT ON COLUMN notification_core.notifications.title IS
    '알림 제목 (최대 200자).';
COMMENT ON COLUMN notification_core.notifications.body IS
    '알림 본문 (최대 1000자).';
COMMENT ON COLUMN notification_core.notifications.link_url IS
    '알림 클릭 시 이동할 URL (최대 2048자). NULL 이면 링크 없음.';
COMMENT ON COLUMN notification_core.notifications.payload IS
    '확장 데이터 JSONB. v 키(스키마 버전)를 반드시 포함해야 한다.';
COMMENT ON COLUMN notification_core.notifications.dedup_key IS
    '중복 발송 방지 키. UNIQUE INDEX. 동일 key 재발송 시 idempotent 처리.';
COMMENT ON COLUMN notification_core.notifications.is_read IS
    '읽음 여부. FALSE = 미확인.';
COMMENT ON COLUMN notification_core.notifications.read_at IS
    '최초 읽음 시각. NULL 이면 아직 미확인.';
COMMENT ON COLUMN notification_core.notifications.version IS
    'Optimistic lock 버전.';
COMMENT ON COLUMN notification_core.notifications.created_at IS
    '알림 생성(발송) 시각.';
COMMENT ON COLUMN notification_core.notifications.updated_at IS
    '최종 변경 시각.';


-- -----------------------------------------------------
-- source: V003__create_notification_preferences.sql
-- -----------------------------------------------------
-- V003__create_notification_preferences.sql
-- notification_core 스키마에 사용자별 알림 수신 환경설정 테이블을 생성한다.
-- user_id UNIQUE 제약으로 사용자 1명당 1 row 를 보장한다.
-- MSA 분리 원칙: cross-service FK 를 갖지 않는다.

CREATE TABLE notification_core.notification_preferences
(
    id                          UUID        NOT NULL,
    user_id                     UUID        NOT NULL,
    raid_notification_enabled   BOOLEAN     NOT NULL DEFAULT TRUE,
    pickup_notification_enabled BOOLEAN     NOT NULL DEFAULT TRUE,
    report_notification_enabled BOOLEAN     NOT NULL DEFAULT TRUE,
    system_notification_enabled BOOLEAN     NOT NULL DEFAULT TRUE,
    marketing_enabled           BOOLEAN     NOT NULL DEFAULT FALSE,
    push_notification_enabled   BOOLEAN     NOT NULL DEFAULT TRUE,
    version                     INTEGER     NOT NULL DEFAULT 0,
    created_at                  TIMESTAMPTZ NOT NULL,
    updated_at                  TIMESTAMPTZ NOT NULL,
    CONSTRAINT pk_notification_preferences PRIMARY KEY (id),
    CONSTRAINT uq_notification_pref_user_id UNIQUE (user_id)
);

COMMENT ON TABLE notification_core.notification_preferences IS
    '사용자별 알림 수신 환경설정. user_id 당 1 row. idempotent get-or-create 로 관리.';
COMMENT ON COLUMN notification_core.notification_preferences.id IS
    '환경설정 ID (UUIDv7).';
COMMENT ON COLUMN notification_core.notification_preferences.user_id IS
    '사용자 ID. MSA 분리로 FK 없음. UNIQUE 제약으로 1 user = 1 row 보장.';
COMMENT ON COLUMN notification_core.notification_preferences.raid_notification_enabled IS
    '레이드(로봇 수거 작업) 관련 알림 수신 여부. 기본 TRUE.';
COMMENT ON COLUMN notification_core.notification_preferences.pickup_notification_enabled IS
    '수거 완료 알림 수신 여부. 기본 TRUE.';
COMMENT ON COLUMN notification_core.notification_preferences.report_notification_enabled IS
    '리포트/통계 알림 수신 여부. 기본 TRUE.';
COMMENT ON COLUMN notification_core.notification_preferences.system_notification_enabled IS
    '시스템 공지 알림 수신 여부. 기본 TRUE.';
COMMENT ON COLUMN notification_core.notification_preferences.marketing_enabled IS
    '마케팅/이벤트 알림 수신 여부. 기본 FALSE (opt-in).';
COMMENT ON COLUMN notification_core.notification_preferences.push_notification_enabled IS
    'Web Push 전체 수신 on/off. FALSE 이면 모든 push 발송 차단. 기본 TRUE.';
COMMENT ON COLUMN notification_core.notification_preferences.version IS
    'Optimistic lock 버전.';
COMMENT ON COLUMN notification_core.notification_preferences.created_at IS
    '환경설정 최초 생성 시각.';
COMMENT ON COLUMN notification_core.notification_preferences.updated_at IS
    '환경설정 최종 변경 시각.';

