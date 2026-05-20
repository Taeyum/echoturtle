package kr.echoturtle.engagement.application.event;

import kr.echoturtle.engagement.domain.RaidType;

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
 * <p>{@code raidType} 은 consumer (robot-collection-service raid_view projection) 측 upsert 시
 * raid_type 결정에 사용된다. out-of-order 이벤트 도달 시나리오에서 created 이벤트 없이도
 * upsert 가 가능하도록 payload 에 포함한다.</p>
 *
 * @param raidId             취소된 레이드 ID
 * @param raidType           레이드 유형 (CITIZEN 또는 OFFICIAL)
 * @param cancelledAt        취소 일시 (만료 취소의 경우 endAt 기준)
 * @param participantUserIds APPLIED 또는 VERIFIED 상태인 참여자 사용자 ID 목록
 * @since 2026-05-11
 */
public record RaidCancelledEvent(
        UUID raidId,
        RaidType raidType,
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
