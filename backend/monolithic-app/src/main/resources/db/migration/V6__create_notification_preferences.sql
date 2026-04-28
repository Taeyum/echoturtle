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
