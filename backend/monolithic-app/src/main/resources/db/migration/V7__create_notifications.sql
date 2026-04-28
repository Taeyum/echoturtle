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
