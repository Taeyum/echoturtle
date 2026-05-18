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
