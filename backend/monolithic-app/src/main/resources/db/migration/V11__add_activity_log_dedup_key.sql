ALTER TABLE engagement_activity_log
    ADD COLUMN dedup_key VARCHAR(255);

CREATE UNIQUE INDEX uq_engagement_activity_log_dedup_key
    ON engagement_activity_log (dedup_key)
    WHERE dedup_key IS NOT NULL;
