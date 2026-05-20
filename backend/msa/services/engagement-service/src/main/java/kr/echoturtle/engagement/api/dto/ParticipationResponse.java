package kr.echoturtle.engagement.api.dto;

import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 참여 응답 DTO 컨테이너.
 *
 * @since 2026-05-11
 */
public final class ParticipationResponse {

    private ParticipationResponse() {}

    /**
     * 참여 단건 응답 DTO — monolithic {@code ParticipationResponse} contract 정합.
     *
     * <p>frontend 는 monolithic schema (`id`) 로 기대하므로 필드명을 유지한다.</p>
     *
     * @param id                   참여 ID
     * @param raidId               레이드 ID
     * @param userId               사용자 ID
     * @param status               참여 상태
     * @param actorStateAtCreation 참여 시점 계정 상태
     * @param appliedAt            신청 일시
     * @param verifiedAt           인증 일시
     * @param completedAt          완료 일시
     * @param cancelledAt          취소 일시
     * @since 2026-05-11
     */
    public record Detail(
            UUID id,
            UUID raidId,
            UUID userId,
            ParticipationStatus status,
            ActorState actorStateAtCreation,
            OffsetDateTime appliedAt,
            OffsetDateTime verifiedAt,
            OffsetDateTime completedAt,
            OffsetDateTime cancelledAt
    ) {
        /**
         * {@link EngagementParticipation} 도메인 엔티티를 응답 DTO 로 변환한다.
         *
         * @param participation 참여 엔티티
         * @return Detail DTO
         * @since 2026-05-11
         */
        public static Detail from(final EngagementParticipation participation) {
            return new Detail(
                    participation.getId(),
                    participation.getRaidId(),
                    participation.getUserId(),
                    participation.getStatus(),
                    participation.getActorStateAtCreation(),
                    participation.getAppliedAt(),
                    participation.getVerifiedAt(),
                    participation.getCompletedAt(),
                    participation.getCancelledAt()
            );
        }
    }
}
