package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp._support.AbstractPostgresContainerTest;
import kr.echoturtle.monolithicapp.engagement.application.scheduler.RaidAutoCompletionScheduler;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.timeout;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DisplayName("Raid auto-completion PostgreSQL integration test")
class RaidAutoCompletionIntegrationTest extends AbstractPostgresContainerTest {

    private static final OffsetDateTime NOW = OffsetDateTime.now(ZoneOffset.UTC);

    @Autowired
    private RaidAutoCompletionService raidAutoCompletionService;

    @Autowired
    private RaidRepository raidRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private NotificationProducerPort notificationProducerPort;

    @MockitoBean
    private TurtleExperienceService turtleExperienceService;

    @AfterEach
    void cleanUp() {
        this.participationRepository.deleteAllInBatch();
        this.raidRepository.deleteAllInBatch();
        this.userRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("scheduler completes expired active raid and clears active QR session")
    void scheduler_completesExpiredActiveRaid_persistsStateAndClearsQrSession() {
        final User registeredParticipant = saveRegisteredUser("auto-complete-participant");
        final Raid expired = saveActiveRaid("expired raid", NOW.minusMinutes(30));
        final Raid notExpired = saveActiveRaid("not expired raid", NOW.plusMinutes(30));
        saveVerifiedParticipation(expired.getId(), registeredParticipant.getId(), ActorState.REGISTERED);

        final RaidAutoCompletionScheduler schedulerRunner = new RaidAutoCompletionScheduler(
                this.raidRepository,
                this.raidAutoCompletionService,
                Clock.systemUTC()
        );
        schedulerRunner.completeExpiredActiveRaids();

        final Raid completedRaid = this.raidRepository.findById(expired.getId()).orElseThrow();
        final Raid activeRaid = this.raidRepository.findById(notExpired.getId()).orElseThrow();
        assertThat(completedRaid.getStatus()).isEqualTo(RaidStatus.COMPLETED);
        assertThat(completedRaid.getEndAt()).isBefore(NOW);
        assertThat(completedRaid.getActiveQrTokenHash()).isNull();
        assertThat(completedRaid.getActiveQrIssuedAt()).isNull();
        assertThat(completedRaid.getActiveQrExpiresAt()).isNull();
        assertThat(activeRaid.getStatus()).isEqualTo(RaidStatus.ACTIVE);
        assertThat(activeRaid.getActiveQrTokenHash()).isNotNull();
    }

    @Test
    @DisplayName("after-commit notification failure does not roll back completion or settlement")
    void autoCompletion_afterCommitNotificationFailure_keepsCommittedCompletionAndRunsSettlement() {
        final User firstParticipant = saveRegisteredUser("boundary-first");
        final User failedParticipant = saveRegisteredUser("boundary-failed");
        final Raid raid = saveActiveRaid("transaction boundary raid", NOW.minusMinutes(5));
        saveVerifiedParticipation(raid.getId(), firstParticipant.getId(), ActorState.REGISTERED);
        saveVerifiedParticipation(raid.getId(), failedParticipant.getId(), ActorState.REGISTERED);
        willThrow(new IllegalStateException("notification failed"))
                .given(this.notificationProducerPort)
                .createRaidEnd(raid.getId(), failedParticipant.getId());

        final boolean completed = this.raidAutoCompletionService.completeExpiredActiveRaid(raid.getId());

        final Raid savedRaid = this.raidRepository.findById(raid.getId()).orElseThrow();
        assertThat(completed).isTrue();
        assertThat(savedRaid.getStatus()).isEqualTo(RaidStatus.COMPLETED);
        assertThat(savedRaid.getActiveQrTokenHash()).isNull();
        then(this.notificationProducerPort).should(timeout(5000))
                .createRaidEnd(raid.getId(), firstParticipant.getId());
        then(this.notificationProducerPort).should(timeout(5000))
                .createRaidEnd(raid.getId(), failedParticipant.getId());
        then(this.turtleExperienceService).should(timeout(5000))
                .awardCitizenHostBonus(any(Raid.class), eq(2));
    }

    private User saveRegisteredUser(final String prefix) {
        return this.userRepository.saveAndFlush(User.newRegistered(
                UUID.randomUUID(),
                prefix + "-" + UUID.randomUUID() + "@example.com",
                prefix
        ));
    }

    private Raid saveActiveRaid(final String title, final OffsetDateTime endAt) {
        final Raid raid = Raid.builder()
                .id(UUID.randomUUID())
                .raidType(RaidType.OFFICIAL)
                .status(RaidStatus.SCHEDULED)
                .title(title)
                .capacity(10)
                .scheduledAt(NOW.minusHours(1))
                .endAt(endAt)
                .build();
        raid.activate(NOW.minusMinutes(50));
        raid.issueActiveQrTokenHash(
                UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", ""),
                NOW.minusMinutes(50),
                NOW.plusMinutes(10)
        );
        return this.raidRepository.saveAndFlush(raid);
    }

    private Participation saveVerifiedParticipation(
            final UUID raidId,
            final UUID userId,
            final ActorState actorState) {
        final Participation participation = Participation.builder()
                .id(UUID.randomUUID())
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(actorState)
                .build();
        participation.markVerified("qr-hash", NOW.minusMinutes(10));
        return this.participationRepository.saveAndFlush(participation);
    }

}
