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
