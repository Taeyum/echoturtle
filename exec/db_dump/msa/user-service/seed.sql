-- =====================================================
-- MSA user-service — Seed Data
-- Generated from Flyway migrations (concatenated in version order).
-- DO NOT EDIT MANUALLY. Re-run aggregator if migrations change.
-- =====================================================


-- -----------------------------------------------------
-- source: V009__local_super_admin_seed.sql
-- -----------------------------------------------------
-- =============================================================================
-- user-service V009: local/dev 환경 SUPER_ADMIN seed
-- 사유: V007__restore_super_admin_role.sql 이 bootstrap-emails 매칭 ADMIN 이
--       존재하지 않으면 RAISE EXCEPTION 으로 부팅 차단. 신규 DB / docker-compose
--       로컬 환경에서는 ADMIN 사용자 자체가 없으므로 항상 fail.
-- 정책: dev/local 환경에서만 cso@echoturtle.kr SUPER_ADMIN 시드 INSERT (idempotent).
--       prod 에서도 안전 — UPDATE 가 0건이면 INSERT, 이미 존재하면 NOP.
-- =============================================================================
SET search_path TO user_core, public;

-- V004 의 users_state_role_consistency CHECK 제약 — REGISTERED 분기는
-- role IS NOT NULL + email IS NOT NULL + promoted_at IS NOT NULL + anonymized_at IS NULL
-- 을 모두 만족해야 한다. 따라서 promoted_at 도 함께 INSERT.
INSERT INTO user_core.users (
    id,
    email,
    nickname,
    role,
    account_state,
    promoted_at,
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
    NOW(),
    NULL,
    NOW(),
    NOW()
)
-- id 는 PRIMARY KEY 라 idempotent 보장. 동일 id 충돌 시 SUPER_ADMIN 으로 재승격.
ON CONFLICT (id) DO UPDATE
SET email = EXCLUDED.email,
    role = 'SUPER_ADMIN',
    account_state = 'REGISTERED',
    promoted_at = COALESCE(user_core.users.promoted_at, NOW()),
    anonymized_at = NULL,
    updated_at = NOW();

