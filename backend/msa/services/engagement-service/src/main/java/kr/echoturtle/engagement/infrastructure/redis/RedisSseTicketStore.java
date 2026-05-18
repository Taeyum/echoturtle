package kr.echoturtle.engagement.infrastructure.redis;

import kr.echoturtle.engagement.application.port.out.SseTicketStorePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Redis 기반 SSE ticket 저장소 어댑터.
 *
 * <p>key 구조: {@code sse:ticket:{ticket}}, value: {@code userId:raidId} (콜론 구분).</p>
 * <p>발급은 {@code SETEX}, 소비는 {@code GETDEL}로 원자적 1회 소비를 보장한다.</p>
 *
 * <p><b>단일 Pod MVP 전제</b>: Redis는 공유 외부 저장소이므로 단일 Pod, 멀티 Pod 모두 동작한다.
 * EmitterRegistry 가 멀티 Pod 로 확장될 때 별도 변경이 필요하지 않다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisSseTicketStore implements SseTicketStorePort {

    private static final String KEY_PREFIX = "sse:ticket:";
    private static final String PAYLOAD_SEPARATOR = ":";

    private final StringRedisTemplate redisTemplate;

    /**
     * ticket을 발급하고 Redis에 TTL과 함께 저장한다.
     *
     * @param userId 발급 대상 사용자 ID (null 불가)
     * @param raidId 구독 대상 raid ID (null 불가)
     * @param ttl    ticket 유효 기간
     * @return 발급된 opaque ticket (UUID 문자열)
     * @throws IllegalArgumentException userId 또는 raidId가 null인 경우
     */
    @Override
    public String issue(final UUID userId, final UUID raidId, final Duration ttl) {
        if (userId == null || raidId == null) {
            throw new IllegalArgumentException("userId and raidId are required for SSE ticket");
        }
        final String ticket = UUID.randomUUID().toString();
        final String key = KEY_PREFIX + ticket;
        final String value = userId + PAYLOAD_SEPARATOR + raidId;
        this.redisTemplate.opsForValue().set(key, value, ttl);
        return ticket;
    }

    /**
     * ticket을 원자적으로 조회하고 즉시 삭제하여 1회 소비를 보장한다.
     *
     * @param ticket 검증 대상 ticket 문자열
     * @return 유효한 ticket이면 {@link TicketPayload}, 만료·미존재·소비 완료이면 empty
     */
    @Override
    public Optional<TicketPayload> consume(final String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return Optional.empty();
        }
        final String key = KEY_PREFIX + ticket;
        final String value = this.redisTemplate.opsForValue().getAndDelete(key);
        if (value == null) {
            return Optional.empty();
        }
        return this.parsePayload(value);
    }

    private Optional<TicketPayload> parsePayload(final String value) {
        final int sep = value.indexOf(PAYLOAD_SEPARATOR);
        if (sep < 0) {
            log.warn("SSE ticket payload 구분자 없음: 잘못된 형식");
            return Optional.empty();
        }
        try {
            final UUID userId = UUID.fromString(value.substring(0, sep));
            final String raidPart = value.substring(sep + 1);
            if (raidPart.isBlank()) {
                log.warn("SSE ticket raidId 빈 값");
                return Optional.empty();
            }
            final UUID raidId = UUID.fromString(raidPart);
            return Optional.of(new TicketPayload(userId, raidId));
        } catch (final IllegalArgumentException e) {
            log.warn("SSE ticket payload 파싱 실패: UUID 형식 오류");
            return Optional.empty();
        }
    }
}
