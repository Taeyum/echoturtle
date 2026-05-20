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
