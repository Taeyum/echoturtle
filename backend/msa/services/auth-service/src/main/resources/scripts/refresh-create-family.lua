-- refresh-create-family.lua
-- 신규 Refresh Token family 를 원자적으로 등록한다.
-- 주의: rt:user:<userId> SADD 와 EXPIRE 를 Java 코드에서 분리하면 TTL race 가 발생하므로
--       반드시 Lua 로 원자 등록한다.
-- 주의: 단일 Redis 인스턴스 전제. Redis Cluster 환경에서는 hash slot 보장 불가.
--
-- KEYS[1] = rt:family:<familyId>
-- KEYS[2] = rt:jti:<jti>
-- KEYS[3] = rt:user:<userId>
-- KEYS[4] = rt:family:user:<familyId>
-- ARGV[1] = familyId (string)
-- ARGV[2] = jti (string)
-- ARGV[3] = userId (string)
-- ARGV[4] = ttl seconds
-- 반환: "OK"

redis.call('SET', KEYS[1], ARGV[2], 'EX', ARGV[4])
redis.call('SET', KEYS[2], 'VALID', 'EX', ARGV[4])
redis.call('SADD', KEYS[3], ARGV[1])
redis.call('SET', KEYS[4], ARGV[3], 'EX', ARGV[4])

-- 신규 TTL(ARGV[4]) 이 기존 TTL 보다 길 경우에만 EXPIRE 로 연장한다.
-- TTL 이 같거나 짧으면 호출하지 않는다.
local currentTtl = redis.call('TTL', KEYS[3])
if currentTtl < 0 or currentTtl < tonumber(ARGV[4]) then
    redis.call('EXPIRE', KEYS[3], ARGV[4])
end

return 'OK'
