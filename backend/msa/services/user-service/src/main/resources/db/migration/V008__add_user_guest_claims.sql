-- =============================================================================
-- user-service V008: 게스트 자격 흡수 감사 테이블 추가
-- 설계 근거: user_oauth_links 에 guest_user_id 컬럼을 추가하는 대신 별도 테이블을 분리하여
--   - (user_id, guest_user_id) 유니크 제약으로 idempotency 보장
--   - 흡수 이력을 독립적으로 감사할 수 있도록 설계
-- =============================================================================
SET search_path TO user_core, public;

-- user_guest_claims: REGISTERED 사용자가 게스트 자격을 흡수한 이력
CREATE TABLE IF NOT EXISTS user_core.user_guest_claims (
    id              UUID        NOT NULL,
    user_id         UUID        NOT NULL,
    guest_user_id   UUID        NOT NULL,
    claimed_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT user_guest_claims_pkey PRIMARY KEY (id),
    CONSTRAINT user_guest_claims_user_fk
        FOREIGN KEY (user_id) REFERENCES user_core.users (id) ON DELETE CASCADE,
    CONSTRAINT user_guest_claims_unique UNIQUE (user_id, guest_user_id)
);

CREATE INDEX IF NOT EXISTS user_guest_claims_user_idx      ON user_core.user_guest_claims (user_id);
CREATE INDEX IF NOT EXISTS user_guest_claims_guest_idx     ON user_core.user_guest_claims (guest_user_id);

COMMENT ON TABLE  user_core.user_guest_claims               IS '게스트 자격 흡수 감사 이력';
COMMENT ON COLUMN user_core.user_guest_claims.user_id       IS 'REGISTERED 사용자 ID (흡수 주체)';
COMMENT ON COLUMN user_core.user_guest_claims.guest_user_id IS '흡수된 게스트 사용자 ID';
COMMENT ON COLUMN user_core.user_guest_claims.claimed_at    IS '흡수 처리 시각';
