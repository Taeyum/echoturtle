ALTER TABLE users
    ADD COLUMN IF NOT EXISTS claimed_at TIMESTAMPTZ NULL;

COMMENT ON COLUMN users.claimed_at IS 'Guest session claim audit timestamp';
