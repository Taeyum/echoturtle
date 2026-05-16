-- =============================================================================
-- user-service V004: users 테이블 누락 7컬럼 추가
-- 사유: monolithic-app users 테이블과 컬럼 정합성 복원 (운영 데이터 손실 방지)
-- =============================================================================
SET search_path TO user_core, public;

-- -----------------------------------------------------------------------------
-- 1. 누락 7컬럼 추가
-- -----------------------------------------------------------------------------
ALTER TABLE user_core.users
    ADD COLUMN IF NOT EXISTS guest_id          uuid,
    ADD COLUMN IF NOT EXISTS email             varchar(255),
    ADD COLUMN IF NOT EXISTS profile_image_url text,
    ADD COLUMN IF NOT EXISTS promoted_at       timestamptz,
    ADD COLUMN IF NOT EXISTS anonymized_at     timestamptz,
    ADD COLUMN IF NOT EXISTS last_active_at    timestamptz NOT NULL DEFAULT now(),
    ADD COLUMN IF NOT EXISTS claimed_at        timestamptz;

COMMENT ON COLUMN user_core.users.guest_id          IS '게스트 세션 식별자 (GUEST 상태에서 NOT NULL, REGISTERED 전환 후 NULL 가능)';
COMMENT ON COLUMN user_core.users.email             IS 'REGISTERED 사용자 이메일 (GUEST 상태/익명화 후 NULL)';
COMMENT ON COLUMN user_core.users.profile_image_url IS '프로필 이미지 URL 또는 data URL (nullable)';
COMMENT ON COLUMN user_core.users.promoted_at       IS 'GUEST→REGISTERED 전환 시각 (REGISTERED 상태에서 NOT NULL)';
COMMENT ON COLUMN user_core.users.anonymized_at     IS '소프트 삭제(익명화) 시각. NULL이면 활성 사용자';
COMMENT ON COLUMN user_core.users.last_active_at    IS '마지막 활동 시각 — touch() 로 갱신';
COMMENT ON COLUMN user_core.users.claimed_at        IS '게스트 쿠키 흡수 감사 시각';

-- -----------------------------------------------------------------------------
-- 2. nickname 길이 정합 (monolithic: varchar(50) → MSA: varchar(64))
-- -----------------------------------------------------------------------------
ALTER TABLE user_core.users
    ALTER COLUMN nickname TYPE varchar(64);

-- -----------------------------------------------------------------------------
-- 3. role 컬럼 NOT NULL → NULL 허용 (GUEST 상태에서 role=NULL 허용)
--    기존 GUEST row의 role='USER' 값을 NULL로 정정
-- -----------------------------------------------------------------------------
ALTER TABLE user_core.users
    ALTER COLUMN role DROP NOT NULL;

-- GUEST 상태 row의 role을 NULL로 정정 (CHECK 제약 3분기 충족)
UPDATE user_core.users
   SET role = NULL
 WHERE account_state = 'GUEST';

-- -----------------------------------------------------------------------------
-- 4. Precondition: 기존 활성 REGISTERED row 가 email/promoted_at 누락 상태인지 사전 검증
--    V001 시점에는 email/promoted_at 컬럼이 없었기에 ADD COLUMN 직후 모두 NULL.
--    이대로 3분기 CHECK 제약을 추가하면 기존 REGISTERED row 가 분기 2 (활성) 조건
--    (email IS NOT NULL, promoted_at IS NOT NULL) 를 만족하지 못하여 ADD CONSTRAINT
--    자체가 실패한다. 빈 문자열 backfill 은 데이터 정합성을 깨므로 사용하지 않고,
--    누락 row 가 존재하면 운영자가 사전 보정하도록 명시적 RAISE EXCEPTION 으로 차단.
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    bad_count integer;
BEGIN
    SELECT COUNT(*) INTO bad_count
      FROM user_core.users
     WHERE account_state = 'REGISTERED'
       AND anonymized_at IS NULL
       AND (email IS NULL OR promoted_at IS NULL);

    IF bad_count > 0 THEN
        RAISE EXCEPTION 'V004 migration aborted: % active REGISTERED row(s) with NULL email/promoted_at 발견. 운영 데이터 보정(email/promoted_at 채움) 후 재시도 필요.', bad_count;
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 5. 기존 CHECK 제약 제거 후 3분기 제약으로 교체
-- -----------------------------------------------------------------------------
ALTER TABLE user_core.users
    DROP CONSTRAINT IF EXISTS users_account_state_chk,
    DROP CONSTRAINT IF EXISTS users_role_chk,
    DROP CONSTRAINT IF EXISTS users_state_role_consistency;

-- 3분기 CHECK 제약:
--   분기 1 GUEST:        account_state='GUEST', role IS NULL, guest_id IS NOT NULL, email IS NULL, promoted_at IS NULL, anonymized_at IS NULL
--   분기 2 REGISTERED:   account_state='REGISTERED', role IS NOT NULL, email IS NOT NULL, promoted_at IS NOT NULL, anonymized_at IS NULL
--   분기 3 익명화:        account_state='REGISTERED', anonymized_at IS NOT NULL, email IS NULL, nickname IS NULL, profile_image_url IS NULL
ALTER TABLE user_core.users
    ADD CONSTRAINT users_state_role_consistency CHECK (
        (
            account_state = 'GUEST'
            AND role IS NULL
            AND guest_id IS NOT NULL
            AND email IS NULL
            AND promoted_at IS NULL
            AND anonymized_at IS NULL
        )
        OR (
            account_state = 'REGISTERED'
            AND role IS NOT NULL
            AND email IS NOT NULL
            AND promoted_at IS NOT NULL
            AND anonymized_at IS NULL
        )
        OR (
            account_state = 'REGISTERED'
            AND anonymized_at IS NOT NULL
            AND email IS NULL
            AND nickname IS NULL
            AND profile_image_url IS NULL
        )
    );

-- -----------------------------------------------------------------------------
-- 6. 인덱스 추가
-- -----------------------------------------------------------------------------

-- 활성 이메일 case-insensitive partial unique index (익명화 row 제외)
-- monolithic 정합: CREATE UNIQUE INDEX users_email_uk ON users (LOWER(email)) WHERE ...
CREATE UNIQUE INDEX IF NOT EXISTS users_email_uk
    ON user_core.users (LOWER(email))
    WHERE email IS NOT NULL AND anonymized_at IS NULL;

-- 게스트 조회용 인덱스
CREATE INDEX IF NOT EXISTS idx_users_guest_id
    ON user_core.users (guest_id)
    WHERE guest_id IS NOT NULL;

-- 마지막 활동 시각 정렬 인덱스
CREATE INDEX IF NOT EXISTS idx_users_last_active_at
    ON user_core.users (last_active_at DESC);
