package kr.echoturtle.engagement.api;

import kr.echoturtle.engagement.api.dto.MyParticipationResponse;
import kr.echoturtle.engagement.application.query.MyParticipationView;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.Raid;

/**
 * application-layer projection {@link MyParticipationView} 를 api 응답 DTO
 * {@link MyParticipationResponse} 로 변환하는 헬퍼.
 *
 * <p>application 이 api.dto 의존을 갖지 않도록 mapping 책임을 api layer 에 둔다.
 * {@link MyParticipationController} 와 {@link UsersMeParticipationsAliasController}
 * 가 동일 변환을 공유한다.</p>
 *
 * @since 2026-05-20
 */
final class MyParticipationResponseMapper {

    private MyParticipationResponseMapper() {
    }

    /**
     * projection 1건을 응답 DTO 로 변환한다.
     *
     * @param view application-layer projection
     * @return monolithic-app byte-equal 응답 DTO
     */
    static MyParticipationResponse toResponse(final MyParticipationView view) {
        final EngagementParticipation participation = view.participation();
        final Raid raid = view.raid();
        final MyParticipationResponse.RaidSummary raidSummary = new MyParticipationResponse.RaidSummary(
                raid.getId(), raid.getTitle(), raid.getStatus(), raid.getRaidType());
        return new MyParticipationResponse(
                participation.getId(),
                participation.getRaidId(),
                raidSummary,
                participation.getUserId(),
                participation.getActorStateAtCreation(),
                participation.getStatus(),
                participation.getAppliedAt(),
                participation.getVerifiedAt(),
                participation.getCompletedAt(),
                participation.getCancelledAt(),
                view.earnedPoints(),
                view.description());
    }
}
