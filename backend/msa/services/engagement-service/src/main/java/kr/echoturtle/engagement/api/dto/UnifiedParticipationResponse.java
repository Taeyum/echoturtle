package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 참여 통합 응답 DTO.
 *
 * <p>단일 참여 정보와 해당 사용자 요약 정보를 포함하여 클라이언트에 전달한다.
 * {@link UserSummary} 는 user-service 의 {@code BatchUserSummaryResponse.UserSummary} 와 동일한 4 필드 계약을 따른다.</p>
 *
 * <p>frontend 는 monolithic schema (`id`) 로 기대하므로 필드명을 유지한다.</p>
 *
 * @param id                   참여 ID
 * @param raidId               레이드 ID
 * @param user                 참여자 요약 정보
 * @param status               참여 상태
 * @param actorStateAtCreation 참여 시점 계정 상태
 * @param appliedAt            신청 일시
 * @param verifiedAt           인증 일시
 * @param completedAt          완료 일시
 * @param cancelledAt          취소 일시
 * @since 2026-05-17
 */
public record UnifiedParticipationResponse(
        UUID id,
        UUID raidId,
        UserSummary user,
        ParticipationStatus status,
        ActorState actorStateAtCreation,
        OffsetDateTime appliedAt,
        OffsetDateTime verifiedAt,
        OffsetDateTime completedAt,
        OffsetDateTime cancelledAt
) {

    /**
     * 참여자 사용자 요약 DTO.
     *
     * <p>user-service {@code POST /internal/users/summary/batch} 응답 필드와 동일한 계약을 따른다.</p>
     *
     * @param id           사용자 ID
     * @param accountState 계정 상태 (GUEST | REGISTERED)
     * @param role         사용자 역할 (GUEST 이면 null)
     * @param nickname     닉네임 (익명화 또는 미설정이면 null)
     * @since 2026-05-17
     */
    public record UserSummary(
            UUID id,
            String accountState,
            String role,
            String nickname
    ) {}

    /**
     * {@link EngagementParticipation} 엔티티와 사용자 요약 정보를 조합하여 통합 응답 DTO 를 생성한다.
     *
     * @param participation 참여 엔티티
     * @param userSummary   사용자 요약 정보 (null 허용 — 사용자 조회 실패 시)
     * @return 통합 참여 응답 DTO
     */
    public static UnifiedParticipationResponse from(
            final EngagementParticipation participation,
            final UserSummary userSummary) {
        return new UnifiedParticipationResponse(
                participation.getId(),
                participation.getRaidId(),
                userSummary,
                participation.getStatus(),
                participation.getActorStateAtCreation(),
                participation.getAppliedAt(),
                participation.getVerifiedAt(),
                participation.getCompletedAt(),
                participation.getCancelledAt()
        );
    }
}
