package kr.echoturtle.monolithicapp.common.security;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * GUEST_SESSION 쿠키 value(opaque) ↔ guestId UUID 매핑을 Redis에서 관리한다.
 *
 * <p>Key 구조: {@code gs:{cookieValue}} = guestId UUID, TTL 30일</p>
 *
 * <p>설계 근거: docs/03_security.md §2.3</p>
 *
 * @since 2026-04-23
 */
@Component
@RequiredArgsConstructor
public class GuestSessionStore {

    private final StringRedisTemplate redis;
    private static final Duration TTL = Duration.ofDays(30);

    /**
     * guestId에 대한 opaque 쿠키 값을 발급하고 Redis에 저장한다.
     *
     * @param guestId 게스트 세션 ID
     * @return 32자리 hex opaque 쿠키 값
     */
    public String issueCookieValue(final UUID guestId) {
        final String value = UUID.randomUUID().toString().replace("-", "");
        this.redis.opsForValue().set("gs:" + value, guestId.toString(), TTL);
        return value;
    }

    /**
     * 쿠키 값으로 guestId를 조회한다.
     *
     * @param cookieValue GUEST_SESSION 쿠키 값
     * @return guestId (쿠키가 없거나 만료된 경우 empty)
     */
    public Optional<UUID> resolve(final String cookieValue) {
        if (cookieValue == null || cookieValue.isBlank()) {
            return Optional.empty();
        }
        final String value = this.redis.opsForValue().get("gs:" + cookieValue);
        return Optional.ofNullable(value).map(UUID::fromString);
    }

    /**
     * 쿠키 TTL을 갱신한다 (sliding session).
     *
     * @param cookieValue GUEST_SESSION 쿠키 값
     */
    public void touch(final String cookieValue) {
        this.redis.expire("gs:" + cookieValue, TTL);
    }

    /**
     * 쿠키 값에 해당하는 Redis 항목을 삭제한다.
     *
     * @param cookieValue GUEST_SESSION 쿠키 값
     */
    public void invalidate(final String cookieValue) {
        if (cookieValue != null && !cookieValue.isBlank()) {
            this.redis.delete("gs:" + cookieValue);
        }
    }
}
