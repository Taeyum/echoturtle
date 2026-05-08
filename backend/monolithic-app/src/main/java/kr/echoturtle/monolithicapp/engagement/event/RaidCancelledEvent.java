package kr.echoturtle.monolithicapp.engagement.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 취소 이벤트.
 *
 * <p>AFTER_COMMIT phase — {@code RaidCancelledNotifier}가 참여자에게 취소 알림을 발송한다.</p>
 * <p>알림 발송 실패가 레이드 취소 트랜잭션을 롤백시키지 않도록 이벤트로 분리한다 (ADR-986 패턴).</p>
 *
 * @param raidId            취소된 레이드 ID
 * @param cancelledAt       취소 일시
 * @param participantUserIds APPLIED 또는 VERIFIED 상태인 참여자 사용자 ID 목록
 * @since 2026-05-08
 */
public record RaidCancelledEvent(
        UUID raidId,
        OffsetDateTime cancelledAt,
        List<UUID> participantUserIds
) {
    public RaidCancelledEvent {
        participantUserIds = List.copyOf(participantUserIds);
    }
}
