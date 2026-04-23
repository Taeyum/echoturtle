package kr.echoturtle.monolithicapp.engagement.dto;

import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 참여 응답 DTO (v3 spec).
 *
 * <p>{@link #from(Participation, UserSummary)} 정적 팩토리로 엔티티와 사용자 요약을 조합한다.</p>
 * <p>{@link UserSummary}는 user 도메인을 참조하지 않고 별도 record로 정의 — 도메인 결합 방지.</p>
 *
 * @param id                  참여 ID
 * @param raidId              레이드 ID
 * @param userId              사용자 ID
 * @param user                사용자 요약 정보
 * @param actorStateAtCreation 참여 시점 계정 상태
 * @param status              참여 상태
 * @param appliedAt           신청 일시
 * @param verifiedAt          QR 인증 일시
 * @param completedAt         정산 완료 일시
 * @param cancelledAt         취소 일시
 * @since 2026-04-23
 */
public record ParticipationResponse(
        UUID id,
        UUID raidId,
        UUID userId,
        UserSummary user,
        ActorState actorStateAtCreation,
        ParticipationStatus status,
        OffsetDateTime appliedAt,
        OffsetDateTime verifiedAt,
        OffsetDateTime completedAt,
        OffsetDateTime cancelledAt
) {

    /**
     * {@link Participation} 엔티티와 사용자 요약으로 응답 DTO를 생성한다.
     *
     * @param p           참여 엔티티
     * @param userSummary 사용자 요약 정보
     * @return 참여 응답 DTO
     * @since 2026-04-23
     */
    public static ParticipationResponse from(final Participation p, final UserSummary userSummary) {
        return new ParticipationResponse(
                p.getId(),
                p.getRaidId(),
                p.getUserId(),
                userSummary,
                p.getActorStateAtCreation(),
                p.getStatus(),
                p.getAppliedAt(),
                p.getVerifiedAt(),
                p.getCompletedAt(),
                p.getCancelledAt()
        );
    }

    /**
     * 참여자 사용자 요약 — user 도메인을 직접 참조하지 않는다.
     *
     * @param id           사용자 ID
     * @param accountState 계정 상태 문자열
     * @param role         역할 문자열
     * @param displayName  표시 이름
     * @since 2026-04-23
     */
    public record UserSummary(UUID id, String accountState, String role, String displayName) {
    }
}
