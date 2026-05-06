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
        List<ParticipantItem> participants
) {

    public static CitizenRecordDetailResponse from(
            final Raid raid,
            final int currentParticipants,
            final String creatorNickname,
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
