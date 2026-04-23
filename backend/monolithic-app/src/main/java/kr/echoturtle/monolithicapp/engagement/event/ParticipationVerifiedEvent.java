package kr.echoturtle.monolithicapp.engagement.event;

import kr.echoturtle.monolithicapp.engagement.domain.ActorState;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * QR 인증 완료 이벤트.
 *
 * <p>AFTER_COMMIT phase + {@code @Async} — {@code TurtleStatsListener}, {@code BadgeAwardListener}가 처리한다.</p>
 * <p>{@code actorStateAtCreation = GUEST}이면 포인트 적립을 스킵한다 (BR-RAID-007).</p>
 * <p>AFTER_COMMIT + @Async 조합으로 인증 API 응답 지연을 방지한다.</p>
 *
 * @param participationId      인증 완료된 참여 ID
 * @param raidId               레이드 ID
 * @param userId               인증 사용자 ID
 * @param actorStateAtCreation 참여 시점의 계정 상태
 * @param verifiedAt           QR 인증 완료 일시
 * @since 2026-04-23
 */
public record ParticipationVerifiedEvent(
        UUID participationId,
        UUID raidId,
        UUID userId,
        ActorState actorStateAtCreation,
        OffsetDateTime verifiedAt
) {
}
