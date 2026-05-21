-- =====================================================
-- V5: users.display_name 컬럼을 nickname 으로 rename
-- ADR-5 (db-column-displayname-to-nickname-rename) ACCEPTED Option A 적용
-- =====================================================

-- 1. 컬럼 rename
ALTER TABLE users RENAME COLUMN display_name TO nickname;

-- 2. users_state_role_consistency CHECK 제약 재생성
--    (익명화 분기에서 display_name IS NULL → nickname IS NULL 로 갱신 필요)
ALTER TABLE users DROP CONSTRAINT users_state_role_consistency;

ALTER TABLE users ADD CONSTRAINT users_state_role_consistency CHECK (
    (account_state = 'GUEST'
        AND role IS NULL
        AND guest_id IS NOT NULL
        AND email IS NULL
        AND promoted_at IS NULL)
    OR
    (account_state = 'REGISTERED'
        AND role IS NOT NULL
        AND email IS NOT NULL
        AND promoted_at IS NOT NULL)
    OR
    -- 익명화된 row (탈퇴 후) — anonymized_at 설정 시 PII 모두 NULL
    (anonymized_at IS NOT NULL
        AND email IS NULL
        AND nickname IS NULL
        AND guest_id IS NULL)
);
