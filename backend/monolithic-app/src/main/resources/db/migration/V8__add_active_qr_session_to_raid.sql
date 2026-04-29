ALTER TABLE engagement_raid
    ADD COLUMN active_qr_token VARCHAR(255),
    ADD COLUMN active_qr_issued_at TIMESTAMPTZ;

CREATE UNIQUE INDEX uq_engagement_raid_active_qr_token
    ON engagement_raid (active_qr_token)
    WHERE active_qr_token IS NOT NULL;
