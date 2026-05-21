-- =====================================================
-- V10: RAID_MANAGER 역할 강등 및 CHECK 제약 재정의
--
-- 배경: RAID_MANAGER 역할을 도메인에서 제거한다.
--   - 기존 RAID_MANAGER row를 USER로 강등
--   - users_role_chk CHECK 제약에서 RAID_MANAGER 제거
-- 대상 제약: users_role_chk (users 테이블)
-- =====================================================

-- 1. 기존 RAID_MANAGER row를 USER로 강등
UPDATE users
SET role = 'USER'
WHERE role = 'RAID_MANAGER';

-- 2. 기존 CHECK 제약 제거
ALTER TABLE users
    DROP CONSTRAINT users_role_chk;

-- 3. RAID_MANAGER를 제외한 새 CHECK 제약 추가
ALTER TABLE users
    ADD CONSTRAINT users_role_chk
        CHECK (role IS NULL OR role IN ('USER', 'ADMIN', 'SUPER_ADMIN'));
