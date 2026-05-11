package kr.echoturtle.monolithicapp.engagement.application.port.out;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * SSE ticket 저장소 Outbound Port.
 *
 * <p>Redis 구현체와 application 계층 사이의 디커플링을 제공한다.
 * ticket 발급은 원자적 SETEX, 소비는 원자적 GETDEL(1회 소비 후 즉시 삭제)로 계약한다.</p>
 *
 * @since 2026-05
 */
public interface SseTicketStorePort {

    /**
     * ticket을 발급하고 지정된 TTL로 저장한다.
     *
     * @param userId 발급 대상 사용자 ID
     * @param raidId 구독 대상 raid ID (null 불가)
     * @param ttl    ticket 유효 기간
     * @return 발급된 opaque ticket (UUID 문자열)
     * @throws IllegalArgumentException userId 또는 raidId가 null인 경우
     */
    String issue(UUID userId, UUID raidId, Duration ttl);

    /**
     * ticket을 검증하고 즉시 소비 삭제한다.
     *
     * <p>GETDEL 방식으로 atomic하게 조회와 삭제를 수행하여 1회 소비를 보장한다.
     * 만료·미존재·이미 소비된 ticket은 모두 empty를 반환한다.</p>
     *
     * @param ticket 검증 대상 ticket 문자열
     * @return 유효한 ticket이면 payload, 그렇지 않으면 empty
     */
    Optional<TicketPayload> consume(String ticket);

    /**
     * ticket 소비 결과 Value Object.
     *
     * @param userId 발급 대상 사용자 ID
     * @param raidId 구독 대상 raid ID
     */
    record TicketPayload(UUID userId, UUID raidId) {

        /**
         * userId와 raidId가 null이 아닌지 검증하는 compact constructor.
         *
         * @throws IllegalArgumentException userId 또는 raidId가 null인 경우
         */
        public TicketPayload {
            if (userId == null || raidId == null) {
                throw new IllegalArgumentException("userId and raidId are required");
            }
        }
    }
}
