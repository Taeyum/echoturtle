package kr.echoturtle.auth.infrastructure.guest;

import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis 기반 {@link GuestSessionResolver} 구현체.
 *
 * <p>monolithic GuestSessionStore와 동일한 키 구조를 사용한다.
 * Key: {@code gs:{cookieValue}} → guestId UUID 문자열, TTL 30일.
 * 쿠키 값이 null/blank이거나 Redis에 항목이 없으면 빈 Optional을 반환한다.</p>
 *
 * @since 2026-05-19
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisGuestSessionResolver implements GuestSessionResolver {

    private static final String KEY_PREFIX = "gs:";

    private final StringRedisTemplate redis;

    /**
     * {@inheritDoc}
     *
     * <p>Redis key {@code gs:{cookieValue}} 의 value를 UUID로 파싱한다.
     * 파싱 실패 시 빈 Optional을 반환하고 warn 로그를 남긴다.</p>
     *
     * @param cookieValue GUEST_SESSION 쿠키 값
     * @return 매핑된 guestId (없거나 만료된 경우 empty)
     */
    @Override
    public Optional<UUID> resolve(final String cookieValue) {
        if (cookieValue == null || cookieValue.isBlank()) {
            return Optional.empty();
        }
        final String raw = this.redis.opsForValue().get(KEY_PREFIX + cookieValue);
        if (raw == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(raw));
        } catch (final IllegalArgumentException ex) {
            log.warn("GUEST_SESSION Redis value가 유효하지 않은 UUID 형식: cookieValue 해시={}", cookieValue.hashCode());
            return Optional.empty();
        }
    }
}
