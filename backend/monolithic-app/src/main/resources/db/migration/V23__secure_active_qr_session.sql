DROP INDEX IF EXISTS uq_engagement_raid_active_qr_token;

ALTER TABLE engagement_raid
    RENAME COLUMN active_qr_token TO active_qr_token_hash;

ALTER TABLE engagement_raid
    ALTER COLUMN active_qr_token_hash TYPE VARCHAR(64),
    ADD COLUMN active_qr_expires_at TIMESTAMPTZ;

UPDATE engagement_raid
SET active_qr_token_hash = NULL,
    active_qr_issued_at = NULL,
    active_qr_expires_at = NULL
WHERE active_qr_token_hash IS NOT NULL;

CREATE UNIQUE INDEX uq_engagement_raid_active_qr_token_hash
    ON engagement_raid (active_qr_token_hash)
    WHERE active_qr_token_hash IS NOT NULL;
