-- =============================================================================
-- user-service V005: SUPER_ADMIN role 하향 변환
-- 사유: monolithic-app 에서 SUPER_ADMIN role 이 존재하던 경우 MSA 기동 시
--      UserRole enum 역직렬화 오류(IllegalArgumentException)로 장애 발생 방지
-- idempotent: 이미 SUPER_ADMIN 이 없으면 UPDATE 0건 + DO 블록 정상 통과
-- =============================================================================
SET search_path TO user_core, public;

-- SUPER_ADMIN row 를 ADMIN 으로 하향 변환
UPDATE user_core.users
   SET role = 'ADMIN'
 WHERE role = 'SUPER_ADMIN';

-- 변환 완료 검증: 여전히 SUPER_ADMIN 이 남아 있으면 마이그레이션 실패
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM user_core.users WHERE role = 'SUPER_ADMIN') THEN
        RAISE EXCEPTION 'V005 migration aborted: SUPER_ADMIN role 변환 실패 — 잔존 row 가 남아 있다';
    END IF;
END $$;
