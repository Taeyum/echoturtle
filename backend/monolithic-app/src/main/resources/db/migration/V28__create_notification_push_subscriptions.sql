-- V28__create_notification_push_subscriptions.sql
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
