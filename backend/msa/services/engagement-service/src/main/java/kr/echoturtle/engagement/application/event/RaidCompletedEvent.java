package kr.echoturtle.engagement.application.event;

import kr.echoturtle.engagement.domain.RaidType;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 레이드가 ACTIVE → COMPLETED 상태로 완료되었을 때 발행되는 도메인 이벤트 페이로드를 정의한다.
 *
 * <p>Transactional Outbox 패턴에 의해 {@link kr.echoturtle.common.event.CloudEventEnvelope} 로
 * 래핑된 후 {@code turtle.raid.lifecycle.v1} 토픽에 발행된다.</p>
 *
 * <p>{@code participantUserIds} 는 user-service 의 notification consumer 가 알림 fan-out 대상자를
 * 결정할 때 사용한다. engagement 는 "누가 영향받았는지" 정보만 제공하고 알림 문구·actionUrl 같은
 * presentation 정책은 user-service 가 보유한다 — bounded context 분리를 위해.</p>
 *
 * @param raidId             완료된 레이드 ID
 * @param raidType           레이드 유형 (CITIZEN 또는 OFFICIAL)
 * @param completedAt        완료 일시
 * @param participantUserIds APPLIED 또는 VERIFIED 상태인 참여자 사용자 ID 목록 (알림 fan-out 대상)
 * @since 2026-05-11
 */
public record RaidCompletedEvent(
        UUID raidId,
        RaidType raidType,
        OffsetDateTime completedAt,
        List<UUID> participantUserIds
) {

    /**
     * 불변 복사본으로 participantUserIds 를 보호하는 compact canonical constructor.
     *
     * @since 2026-05-15
     */
    public RaidCompletedEvent {
        participantUserIds = List.copyOf(participantUserIds);
    }
}
