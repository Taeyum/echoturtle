package kr.echoturtle.monolithicapp.engagement.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 레이드 활성화 이벤트.
 *
 * <p>AFTER_COMMIT phase — {@code RaidActivatedNotifier}가 참여자에게 알림을 발송한다.</p>
 * <p>알림 발송 실패가 레이드 활성화 트랜잭션을 롤백시키지 않도록 이벤트로 분리한다 (ADR-986 패턴).</p>
 *
 * @param raidId                 활성화된 레이드 ID
 * @param activatedAt            활성화 일시
 * @param registeredParticipantUserIds APPLIED 상태이며 REGISTERED 계정인 참여자 사용자 ID 목록
 * @since 2026-05-08
 */
public record RaidActivatedEvent(
        UUID raidId,
        OffsetDateTime activatedAt,
        List<UUID> registeredParticipantUserIds
) {
    public RaidActivatedEvent {
        registeredParticipantUserIds = List.copyOf(registeredParticipantUserIds);
    }
}
