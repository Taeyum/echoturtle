package kr.echoturtle.monolithicapp.notification.infrastructure.ratelimit;

import kr.echoturtle.monolithicapp.notification.application.exception.RateLimitedException;
import kr.echoturtle.monolithicapp.notification.application.port.RateLimiterPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * 사용자별 알림 endpoint 호출 빈도를 제한한다.
 *
 * <p>현재는 일괄 읽음 처리에만 적용된다.
 * Redis의 원자적 INCR + EXPIRE를 Lua 스크립트로 실행하여
 * 슬라이딩 카운터 방식의 token bucket을 구현한다.</p>
 *
 * @since 2026-04-28
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationRateLimiter implements RateLimiterPort {

    /**
     * Lua 스크립트: INCR 후 첫 호출이면 EXPIRE를 원자적으로 설정한다.
     * 반환값: [현재 카운트, 남은 TTL 초(첫 호출이면 windowSeconds)]
     */
    private static final String RATE_LIMIT_LUA = """
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
                redis.call('EXPIRE', KEYS[1], ARGV[1])
            end
            local ttl = redis.call('TTL', KEYS[1])
            return {count, ttl}
            """;

    private static final DefaultRedisScript<List> RATE_LIMIT_SCRIPT;

    static {
        RATE_LIMIT_SCRIPT = new DefaultRedisScript<>();
        RATE_LIMIT_SCRIPT.setScriptText(RATE_LIMIT_LUA);
        RATE_LIMIT_SCRIPT.setResultType(List.class);
    }

    private final StringRedisTemplate redisTemplate;

    /**
     * 사용자별 빈도 제한을 검사하고 초과하면 예외를 던진다.
     *
     * @param userId        요청 사용자 ID
     * @param action        빈도 제한 대상 액션 식별자 (예: "read-all")
     * @param capacity      허용 최대 요청 수
     * @param windowSeconds 슬라이딩 윈도우 크기(초)
     * @throws RateLimitedException 빈도 제한 초과 시
     */
    @Override
    public void check(final UUID userId, final String action, final int capacity, final int windowSeconds) {
        final String key = "notif:" + action + ":rate:" + userId;

        @SuppressWarnings("unchecked")
        final List<Long> result = (List<Long>) this.redisTemplate.execute(
                RATE_LIMIT_SCRIPT,
                List.of(key),
                String.valueOf(windowSeconds));

        if (result == null || result.size() < 2) {
            log.warn("Redis rate limit 스크립트 결과가 예상과 다릅니다. key={}", key);
            return;
        }

        final long count = result.get(0);
        final long ttl = result.get(1);

        if (count > capacity) {
            final int retryAfter = ttl > 0 ? (int) ttl : windowSeconds;
            log.debug("빈도 제한 초과: userId={}, action={}, count={}, retryAfter={}s",
                    userId, action, count, retryAfter);
            throw new RateLimitedException(retryAfter);
        }
    }
}
