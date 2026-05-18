-- =============================================================================
-- user-service V007: SUPER_ADMIN role bootstrap 복원 (V005 reversal)
-- 사유: ADR-970 — 3-tier 역할 모델 재도입. CSO 권한과 일반 운영자(ADMIN) 분리 필요.
-- 정책: echoturtle.security.super-admin-bootstrap-emails 에 명시된 email 만 SUPER_ADMIN 승격.
--       임의 자동 규칙(예: "첫 번째 ADMIN") 절대 금지.
-- idempotent: 이미 SUPER_ADMIN 이 있으면 UPDATE 0건 처리 + DO 블록 정상 통과
-- =============================================================================
SET search_path TO user_core, public;

-- Step 1: bootstrap email 목록과 매칭하는 ADMIN → SUPER_ADMIN 승격
--   local/dev 환경 seed: cso@echoturtle.kr
--   prod 환경: 배포 전 DBA 가 직접 UPDATE 또는 ECHOTURTLE_SUPER_ADMIN_EMAILS env 변수 사용
UPDATE user_core.users
   SET role = 'SUPER_ADMIN'
 WHERE email IN ('cso@echoturtle.kr')
   AND role = 'ADMIN'
   AND account_state = 'REGISTERED'
   AND anonymized_at IS NULL;

-- Step 2: 미매칭 ADMIN 은 ADMIN 유지 (강등 금지)

-- Step 3: 검증 — SUPER_ADMIN count >= 1 확인
--   매칭 email 이 없거나 해당 사용자가 REGISTERED 상태가 아니면 RAISE EXCEPTION
DO $$
BEGIN
    IF (SELECT COUNT(*)
          FROM user_core.users
         WHERE role = 'SUPER_ADMIN'
           AND account_state = 'REGISTERED'
           AND anonymized_at IS NULL) = 0 THEN
        RAISE EXCEPTION 'V007 migration aborted: SUPER_ADMIN bootstrap 실패 — bootstrap-emails 미매칭 또는 해당 사용자 REGISTERED 상태 아님. email 또는 config 확인 필요';
    END IF;
END $$;
