package kr.echoturtle.monolithicapp.engagement.dto;

import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 시민 레이드 기록 상세 응답 DTO.
 *
 * @param raidId              레이드 ID
 * @param type                레이드 유형
 * @param status              레이드 상태
 * @param title               제목
 * @param description         설명
 * @param locationName        장소명
 * @param locationLat         위도
 * @param locationLng         경도
 * @param currentParticipants 현재 참여자 수
 * @param scheduledAt         예정 일시
 * @param endAt               종료 일시
 * @param creatorId           생성자 ID
 * @param creatorNickname     생성자 닉네임
 * @param expired             조회 시각 기준 만료 여부
 * @param participants        참여자 목록
 * @since 2026-04-23
 */
public record CitizenRecordDetailResponse(
        UUID raidId,
        RaidType type,
        RaidStatus status,
        String title,
        String description,
        String locationName,
        Double locationLat,
        Double locationLng,
        Integer currentParticipants,
        OffsetDateTime scheduledAt,
        OffsetDateTime endAt,
        UUID creatorId,
        String creatorNickname,
        boolean expired,
        List<ParticipantItem> participants
) {

    /**
     * {@link Raid} 엔티티와 참여자 정보로 시민 레이드 기록 상세 응답을 생성한다.
     *
     * @param raid                레이드 엔티티
     * @param currentParticipants 현재 참여자 수
     * @param creatorNickname     생성자 닉네임
     * @param now                 조회 기준 시각
     * @param participants        참여자 목록
     * @return 시민 레이드 기록 상세 응답
     * @since 2026-04-23
     */
    public static CitizenRecordDetailResponse from(
            final Raid raid,
            final int currentParticipants,
            final String creatorNickname,
            final OffsetDateTime now,
            final List<ParticipantItem> participants
    ) {
        return new CitizenRecordDetailResponse(
                raid.getId(),
                raid.getRaidType(),
                raid.getStatus(),
                raid.getTitle(),
                raid.getDescription(),
                raid.getLocationName(),
                raid.getLocationLat(),
                raid.getLocationLng(),
                currentParticipants,
                raid.getScheduledAt(),
                raid.getEndAt(),
                raid.getCreatorId(),
                creatorNickname,
                raid.isExpiredAt(now),
                participants
        );
    }

    public record ParticipantItem(
            UUID participationId,
            UUID raidId,
            UUID userId,
            UserSummary user,
            ActorState actorStateAtCreation,
            ParticipationStatus status,
            OffsetDateTime verifiedAt
    ) {
        public static ParticipantItem from(final Participation participation, final UserResponse user) {
            return new ParticipantItem(
                    participation.getId(),
                    participation.getRaidId(),
                    participation.getUserId(),
                    new UserSummary(
                            user.id(),
                            user.accountState(),
                            user.role(),
                            user.nickname()
                    ),
                    participation.getActorStateAtCreation(),
                    participation.getStatus(),
                    participation.getVerifiedAt()
            );
        }
    }

    public record UserSummary(
            UUID id,
            String accountState,
            String role,
            String nickname
    ) {}
}
