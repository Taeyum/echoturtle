package kr.echoturtle.engagement.application.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 레이드가 CANCELLED 상태로 전이되었을 때 발행되는 도메인 이벤트 페이로드를 정의한다.
 *
 * <p>Transactional Outbox 패턴에 의해 {@link kr.echoturtle.common.event.CloudEventEnvelope} 로
 * 래핑된 후 {@code turtle.raid.lifecycle.v1} 토픽에 발행된다.</p>
 *
 * <p>자동 취소(SCHEDULED → CANCELLED) 와 수동 취소(ACTIVE → CANCELLED) 모두 이 이벤트를 사용한다.</p>
 *
 * @param raidId             취소된 레이드 ID
 * @param cancelledAt        취소 일시 (만료 취소의 경우 endAt 기준)
 * @param participantUserIds APPLIED 또는 VERIFIED 상태인 참여자 사용자 ID 목록
 * @since 2026-05-11
 */
public record RaidCancelledEvent(
        UUID raidId,
        OffsetDateTime cancelledAt,
        List<UUID> participantUserIds
) {

    /**
     * 불변 복사본으로 participantUserIds 를 보호하는 compact canonical constructor.
     *
     * @since 2026-05-11
     */
    public RaidCancelledEvent {
        participantUserIds = List.copyOf(participantUserIds);
    }
}
