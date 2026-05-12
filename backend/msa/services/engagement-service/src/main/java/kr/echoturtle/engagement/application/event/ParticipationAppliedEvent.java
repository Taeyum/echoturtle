package kr.echoturtle.engagement.application.event;

import kr.echoturtle.engagement.domain.ActorState;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 레이드 참여가 신청되었을 때 발행되는 도메인 이벤트 페이로드를 정의한다.
 *
 * <p>Transactional Outbox 패턴에 의해 {@link kr.echoturtle.common.event.CloudEventEnvelope} 로
 * 래핑된 후 {@code turtle.participation.verified.v1} 토픽에 발행된다.</p>
 *
 * @param participationId 참여 ID
 * @param raidId          참여 대상 레이드 ID
 * @param userId          참여 사용자 ID
 * @param actorState      참여 시점의 계정 상태
 * @param occurredAt      이벤트 발생 일시
 * @since 2026-05-11
 */
public record ParticipationAppliedEvent(
        UUID participationId,
        UUID raidId,
        UUID userId,
        ActorState actorState,
        OffsetDateTime occurredAt
) {
}
