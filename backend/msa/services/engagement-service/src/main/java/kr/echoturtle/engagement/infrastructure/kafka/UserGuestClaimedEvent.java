package kr.echoturtle.engagement.infrastructure.kafka;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * {@code turtle.user.guest.claimed.v1} Kafka 이벤트 페이로드 역직렬화 record.
 *
 * <p>user-service {@code UserClaimService} 가 게스트 자격 흡수 완료 후 발행하는 Outbox 이벤트의
 * {@code data} 필드와 1:1 정합한다. {@code claimedAt} 은 UTC 기준 흡수 처리 시각이다.</p>
 *
 * <p>이 record 는 역직렬화 전용 DTO 이며, 도메인 모델과 무관하다.</p>
 *
 * @param userId      자격을 흡수한 등록 사용자 ID (신규 소유자)
 * @param guestUserId 흡수된 게스트 사용자 ID (이전 소유자)
 * @param claimedAt   흡수 처리 시각 (UTC)
 * @since 2026-05-19
 */
public record UserGuestClaimedEvent(
        UUID userId,
        UUID guestUserId,
        OffsetDateTime claimedAt
) {
}
