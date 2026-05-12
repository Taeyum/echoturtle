package kr.echoturtle.engagement.application.event;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 사용자에게 뱃지가 새로 수여되었을 때 발행되는 도메인 이벤트 페이로드를 정의한다.
 *
 * <p>Transactional Outbox 패턴에 의해 {@link kr.echoturtle.common.event.CloudEventEnvelope} 로
 * 래핑된 후 {@code turtle.raid.lifecycle.v1} 토픽에 발행된다.</p>
 *
 * @param userBadgeId 수여 기록 ID (user_badges PK)
 * @param userId      수여 대상 사용자 ID
 * @param badgeId     수여된 뱃지 ID
 * @param badgeName   수여된 뱃지 이름
 * @param awardedAt   수여 일시
 * @since 2026-05-11
 */
public record BadgeAwardedEvent(
        UUID userBadgeId,
        UUID userId,
        UUID badgeId,
        String badgeName,
        OffsetDateTime awardedAt
) {
}
