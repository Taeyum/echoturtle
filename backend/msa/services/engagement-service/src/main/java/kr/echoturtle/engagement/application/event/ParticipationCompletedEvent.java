package kr.echoturtle.engagement.application.event;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 참여가 레이드 완료 정산을 통해 VERIFIED → COMPLETED 상태로 전이되었을 때 발행되는 도메인 이벤트 페이로드를 정의한다.
 *
 * <p>Transactional Outbox 패턴에 의해 {@link kr.echoturtle.common.event.CloudEventEnvelope} 로
 * 래핑된 후 {@code turtle.participation.verified.v1} 토픽에 발행된다.</p>
 *
 * @param participationId 참여 ID
 * @param raidId          참여 대상 레이드 ID
 * @param userId          참여 사용자 ID
 * @param pointsAwarded   정산으로 수여된 포인트
 * @param completedAt     정산 완료 일시
 * @since 2026-05-11
 */
public record ParticipationCompletedEvent(
        UUID participationId,
        UUID raidId,
        UUID userId,
        int pointsAwarded,
        OffsetDateTime completedAt
) {
}
