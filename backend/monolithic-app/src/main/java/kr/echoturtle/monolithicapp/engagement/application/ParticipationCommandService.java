package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ParticipationCommandService {

    private final UserService userService;
    private final ParticipationApplyTransactionService participationApplyTransactionService;
    private final TurtleExperienceService turtleExperienceService;
    private final Clock systemClock;

    public ParticipationResponse apply(final UUID raidId, final UUID userId) {
        Objects.requireNonNull(raidId, "raidId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");

        final UserResponse user = this.userService.findById(userId);
        final ActorState snapshot = "GUEST".equalsIgnoreCase(user.accountState())
                ? ActorState.GUEST : ActorState.REGISTERED;
        final OffsetDateTime now = OffsetDateTime.now(this.systemClock);

        final ParticipationApplyResult result = this.participationApplyTransactionService.applyInTransaction(
                raidId,
                userId,
                snapshot,
                now
        );

        if (result.created() && snapshot == ActorState.REGISTERED) {
            this.turtleExperienceService.awardParticipationApplied(
                    result.participation().getId(),
                    raidId,
                    userId,
                    snapshot
            );
        }
        log.info("Raid participation applied - participationId={}, raidId={}, userId={}, actorState={}, created={}",
                result.participation().getId(), raidId, userId, snapshot, result.created());
        return ParticipationResponse.from(result.participation(), toUserSummary(user));
    }

    private ParticipationResponse.UserSummary toUserSummary(final UserResponse user) {
        return new ParticipationResponse.UserSummary(
                user.id(), user.accountState(), user.role(), user.nickname());
    }
}
