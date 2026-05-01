-- refresh-invalidate-family.lua
-- Refresh Token family 폐기를 원자적으로 수행한다.
-- 주의: rt:jti:<activeJti>, rt:user:<userId> 키를 script 내부에서 동적으로 구성하므로
--       Redis Cluster 환경에서는 hash slot 보장 불가.
--       현재 monolith 단일 Redis 인스턴스 전제에서만 사용한다.
--
-- KEYS[1] = rt:family:<familyId>
-- KEYS[2] = rt:family:user:<familyId>
-- ARGV[1] = familyId (string)
-- ARGV[2] = ttl seconds
-- 반환: "INVALIDATED" | "NOT_FOUND"

local active = redis.call('GET', KEYS[1])
local userId = redis.call('GET', KEYS[2])
local touched = 0

if active then
    -- REVOKED 흔적은 남은 TTL 보존이 아니라 표준 refresh TTL 로 다시 기록한다.
    -- logout/reuse/role-change 폐기 이후 탐지와 디버깅에서 같은 보존 시간을 갖게 하기 위함이다.
    redis.call('SET', 'rt:jti:' .. active, 'REVOKED', 'EX', ARGV[2])
    touched = 1
end

if userId then
    redis.call('SREM', 'rt:user:' .. userId, ARGV[1])
    touched = 1
end

local deletedFamily = redis.call('DEL', KEYS[1])
if deletedFamily > 0 then
    touched = 1
end

local deletedReverse = redis.call('DEL', KEYS[2])
if deletedReverse > 0 then
    touched = 1
end

if touched == 1 then
    return 'INVALIDATED'
end

return 'NOT_FOUND'
