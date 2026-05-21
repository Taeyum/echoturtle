-- refresh-rotate.lua
-- Refresh Token rotation을 원자적으로 수행한다.
-- 주의: rt:jti:<active> 키를 KEYS에 명시하지 않으므로 Redis Cluster 환경에서는 hash slot 보장 불가.
--       본 스크립트는 monolith 단일 Redis 인스턴스 환경에서만 안전하다.
--
-- KEYS[1] = rt:family:<familyId>
-- KEYS[2] = rt:jti:<oldJti>
-- KEYS[3] = rt:jti:<newJti>
-- KEYS[4] = rt:user:<userId>
-- KEYS[5] = rt:family:user:<familyId>
-- ARGV[1] = oldJti (string)
-- ARGV[2] = newJti (string)
-- ARGV[3] = ttl seconds
-- ARGV[4] = familyId (string)
-- 반환: "ROTATED" | "REUSE_DETECTED" | "INVALID" | "FAMILY_NOT_FOUND"

local active = redis.call('GET', KEYS[1])
if not active then
    return 'FAMILY_NOT_FOUND'
end

local state = redis.call('GET', KEYS[2])

-- 정상 회전 조건: active == oldJti AND state == VALID
if active == ARGV[1] and state == 'VALID' then
    redis.call('SET', KEYS[1], ARGV[2], 'EX', ARGV[3])
    redis.call('SET', KEYS[2], 'USED', 'EX', ARGV[3])
    redis.call('SET', KEYS[3], 'VALID', 'EX', ARGV[3])
    return 'ROTATED'
end

-- 재사용 감지: oldJti 가 USED 상태인데 다른 jti 가 active → 탈취 의심
if state == 'USED' then
    -- active jti REVOKED + family pointer 삭제 + user index 정리 (cleanup)
    if active then
        redis.call('SET', 'rt:jti:' .. active, 'REVOKED', 'EX', ARGV[3])
    end
    redis.call('DEL', KEYS[1])
    redis.call('SREM', KEYS[4], ARGV[4])
    redis.call('DEL', KEYS[5])
    return 'REUSE_DETECTED'
end

return 'INVALID'
