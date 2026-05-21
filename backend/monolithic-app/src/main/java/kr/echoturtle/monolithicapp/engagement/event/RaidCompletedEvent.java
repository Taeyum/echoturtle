package kr.echoturtle.monolithicapp.engagement.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 완료 이벤트.
 *
 * <p>AFTER_COMMIT phase — {@code RewardSettlementListener}(BR-RAID-007), {@code TurtleStatsListener}가 처리한다.</p>
 * <p>보상 정산은 REQUIRES_NEW 별도 트랜잭션에서 실행한다.
 * 대량 참여자 시 chunk 500건 단위로 트랜잭션을 분리한다 (transaction-management.md).</p>
 *
 * @param raidId 완료된 레이드 ID
 * @param endAt  레이드 종료 일시
 * @since 2026-04-23
 */
public record RaidCompletedEvent(
        UUID raidId,
        OffsetDateTime endAt,
        List<UUID> verifiedParticipantUserIds
) {
    public RaidCompletedEvent {
        verifiedParticipantUserIds = List.copyOf(verifiedParticipantUserIds);
    }
}
