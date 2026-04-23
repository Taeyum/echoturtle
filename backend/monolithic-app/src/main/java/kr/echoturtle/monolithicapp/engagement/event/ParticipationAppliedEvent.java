package kr.echoturtle.monolithicapp.engagement.event;

import kr.echoturtle.monolithicapp.engagement.domain.ActorState;

import java.util.UUID;

/**
 * 참여 신청 이벤트.
 *
 * <p>BEFORE_COMMIT phase에서 처리 — 정원 체크 핸들러(inline 또는 Listener)가 처리한다.</p>
 * <p>Listener에서 예외를 throw하면 동일 트랜잭션이 롤백된다.</p>
 *
 * @param participationId      생성된 참여 ID
 * @param raidId               참여 대상 레이드 ID
 * @param userId               참여 사용자 ID
 * @param actorStateAtCreation 참여 시점의 계정 상태
 * @since 2026-04-23
 */
public record ParticipationAppliedEvent(
        UUID participationId,
        UUID raidId,
        UUID userId,
        ActorState actorStateAtCreation
) {
}
