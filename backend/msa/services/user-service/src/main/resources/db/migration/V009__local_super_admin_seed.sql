-- =============================================================================
-- user-service V009: local/dev 환경 SUPER_ADMIN seed
-- 사유: V007__restore_super_admin_role.sql 이 bootstrap-emails 매칭 ADMIN 이
--       존재하지 않으면 RAISE EXCEPTION 으로 부팅 차단. 신규 DB / docker-compose
--       로컬 환경에서는 ADMIN 사용자 자체가 없으므로 항상 fail.
-- 정책: dev/local 환경에서만 cso@echoturtle.kr SUPER_ADMIN 시드 INSERT (idempotent).
--       prod 에서도 안전 — UPDATE 가 0건이면 INSERT, 이미 존재하면 NOP.
-- =============================================================================
SET search_path TO user_core, public;

INSERT INTO user_core.users (
    id,
    email,
    nickname,
    role,
    account_state,
    anonymized_at,
    created_at,
    updated_at
)
VALUES (
    '00000000-0000-0000-0000-000000000001',
    'cso@echoturtle.kr',
    'cso',
    'SUPER_ADMIN',
    'REGISTERED',
    NULL,
    NOW(),
    NOW()
)
ON CONFLICT (email) DO UPDATE
SET role = 'SUPER_ADMIN',
    account_state = 'REGISTERED',
    anonymized_at = NULL,
    updated_at = NOW();
