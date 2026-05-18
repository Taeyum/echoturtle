-- =============================================================================
-- 테스트 전용 seed: V007 SUPER_ADMIN bootstrap 복원 IT 용 사전 데이터
-- V007 migration 이 cso@echoturtle.kr ADMIN 사용자를 SUPER_ADMIN 으로 승격하므로
-- 해당 사용자를 ADMIN 으로 미리 삽입한다.
-- =============================================================================
INSERT INTO user_core.users
    (id, account_state, role, nickname, email, promoted_at, last_active_at, version, created_at, updated_at)
SELECT
    gen_random_uuid(),
    'REGISTERED',
    'ADMIN',
    'CSO',
    'cso@echoturtle.kr',
    now(),
    now(),
    0,
    now(),
    now()
WHERE NOT EXISTS (
    SELECT 1 FROM user_core.users WHERE email = 'cso@echoturtle.kr'
);
