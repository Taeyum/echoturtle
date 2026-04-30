ALTER TABLE notification_preferences
    ADD COLUMN raid_cancelled_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN participation_approved_enabled BOOLEAN NOT NULL DEFAULT TRUE;
