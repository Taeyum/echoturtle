package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp._support.AbstractPostgresContainerTest;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionMetaResponse;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionResponse;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.dto.QrVerifyRequest;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.domain.User;
import kr.echoturtle.monolithicapp.user.dto.GuestProvisionCommand;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import kr.echoturtle.monolithicapp.user.infrastructure.persistence.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestPropertySource(properties = {
        "qr.session.host-qr-meta-response-enabled=true",
        "qr.session.ttl-minutes=30"
})
@DisplayName("Raid QR session PostgreSQL integration test")
class RaidQrSessionIntegrationTest extends AbstractPostgresContainerTest {

    private static final OffsetDateTime NOW = OffsetDateTime.now(ZoneOffset.UTC);

    @Autowired
    private RaidLifecycleService raidLifecycleService;

    @Autowired
    private ParticipationService participationService;

    @Autowired
    private UserService userService;

    @Autowired
    private RaidRepository raidRepository;

    @Autowired
    private ParticipationRepository participationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private QrTokenHasher qrTokenHasher;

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
    @DisplayName("activation exposes raw QR once, stores only hash, and verifies participation")
    void activeQrSession_activateGetAndVerify_persistsHashOnly() {
        final User creator = saveRegisteredUser("qr-host");
        final UserResponse participant = createGuest();
        final Raid raid = saveScheduledRaid(creator.getId());
        final RaidActor host = hostActor(creator.getId());

        final HostQrSessionResponse issued = this.raidLifecycleService.activateRaid(raid.getId(), host);
        final HostQrSessionMetaResponse meta = this.raidLifecycleService.getHostQrSession(raid.getId(), host);
        final ParticipationResponse participation = this.participationService.apply(raid.getId(), participant.id());
        final ParticipationResponse verified = this.participationService.verify(
                participation.id(),
                new QrVerifyRequest(issued.qrToken()),
                participant.id()
        );

        final Raid savedRaid = this.raidRepository.findById(raid.getId()).orElseThrow();
        final Participation savedParticipation = this.participationRepository.findById(participation.id()).orElseThrow();
        assertThat(issued.status()).isEqualTo("ACTIVE");
        assertThat(issued.issuedAt()).isNotNull();
        assertThat(issued.expiresAt()).isEqualTo(issued.issuedAt().plusMinutes(30));
        assertThat(meta.raidId()).isEqualTo(raid.getId());
        assertThat(meta.issuedAt()).isNotNull();
        assertThat(meta.expiresAt()).isEqualTo(meta.issuedAt().plusMinutes(30));
        assertThat(savedRaid.getStatus()).isEqualTo(RaidStatus.ACTIVE);
        assertThat(savedRaid.getActiveQrTokenHash()).isEqualTo(this.qrTokenHasher.hash(issued.qrToken()));
        assertThat(savedRaid.getActiveQrTokenHash()).isNotEqualTo(issued.qrToken());
        assertThat(verified.status()).isEqualTo(ParticipationStatus.VERIFIED);
        assertThat(savedParticipation.getQrTokenUsed()).isEqualTo(this.qrTokenHasher.hash(issued.qrToken()));
    }

    @Test
    @DisplayName("reissued active QR token invalidates the previous token")
    void activeQrSession_reissue_invalidatesPreviousToken() {
        final User creator = saveRegisteredUser("qr-reissue-host");
        final UserResponse participant = createGuest();
        final Raid raid = saveScheduledRaid(creator.getId());
        final RaidActor host = hostActor(creator.getId());
        final HostQrSessionResponse first = this.raidLifecycleService.activateRaid(raid.getId(), host);
        final ParticipationResponse participation = this.participationService.apply(raid.getId(), participant.id());

        final HostQrSessionResponse reissued = this.raidLifecycleService.reissueActiveQrToken(raid.getId(), host);

        assertThat(reissued.qrToken()).isNotEqualTo(first.qrToken());
        assertThatThrownBy(() -> this.participationService.verify(
                participation.id(),
                new QrVerifyRequest(first.qrToken()),
                participant.id()
        )).isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(EngagementErrorCode.INVALID_QR_TOKEN));

        final ParticipationResponse verified = this.participationService.verify(
                participation.id(),
                new QrVerifyRequest(reissued.qrToken()),
                participant.id()
        );
        final Raid savedRaid = this.raidRepository.findById(raid.getId()).orElseThrow();
        assertThat(verified.status()).isEqualTo(ParticipationStatus.VERIFIED);
        assertThat(savedRaid.getActiveQrTokenHash()).isEqualTo(this.qrTokenHasher.hash(reissued.qrToken()));
    }

    @Test
    @DisplayName("expired active raid rejects query and verify without mutating persistence")
    void expiredRaid_queryAndVerify_rejectsWithoutPersistenceMutation() {
        final User participant = saveRegisteredUser("expired-participant");
        final Raid raid = saveExpiredActiveRaid();
        final Participation participation = saveAppliedParticipation(raid.getId(), participant.getId());

        assertThatThrownBy(() -> this.raidLifecycleService.findById(raid.getId()))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(EngagementErrorCode.RAID_EXPIRED));
        assertThatThrownBy(() -> this.participationService.verify(
                participation.getId(),
                new QrVerifyRequest("expired-qr-token"),
                participant.getId()
        )).isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(EngagementErrorCode.RAID_EXPIRED));

        final Raid savedRaid = this.raidRepository.findById(raid.getId()).orElseThrow();
        final Participation savedParticipation = this.participationRepository.findById(participation.getId()).orElseThrow();
        assertThat(savedRaid.getStatus()).isEqualTo(RaidStatus.ACTIVE);
        assertThat(savedRaid.getActiveQrTokenHash()).isNotNull();
        assertThat(savedParticipation.getStatus()).isEqualTo(ParticipationStatus.APPLIED);
        assertThat(savedParticipation.getVerifiedAt()).isNull();
    }

    private User saveRegisteredUser(final String prefix) {
        return this.userRepository.saveAndFlush(User.newRegistered(
                UUID.randomUUID(),
                prefix + "-" + UUID.randomUUID() + "@example.com",
                prefix
        ));
    }

    private UserResponse createGuest() {
        return this.userService.createGuest(new GuestProvisionCommand(null));
    }

    private Raid saveScheduledRaid(final UUID creatorId) {
        final Raid raid = Raid.builder()
                .id(UUID.randomUUID())
                .raidType(RaidType.CITIZEN)
                .creatorId(creatorId)
                .status(RaidStatus.SCHEDULED)
                .title("QR session integration raid")
                .capacity(10)
                .scheduledAt(NOW.minusMinutes(10))
                .endAt(NOW.plusHours(2))
                .build();
        return this.raidRepository.saveAndFlush(raid);
    }

    private Raid saveExpiredActiveRaid() {
        final Raid raid = Raid.builder()
                .id(UUID.randomUUID())
                .raidType(RaidType.OFFICIAL)
                .status(RaidStatus.SCHEDULED)
                .title("Expired QR contract raid")
                .capacity(10)
                .scheduledAt(NOW.minusHours(2))
                .endAt(NOW.minusMinutes(1))
                .build();
        raid.activate(NOW.minusHours(1));
        raid.issueActiveQrTokenHash(
                this.qrTokenHasher.hash("expired-qr-token"),
                NOW.minusMinutes(20),
                NOW.plusMinutes(10)
        );
        return this.raidRepository.saveAndFlush(raid);
    }

    private Participation saveAppliedParticipation(final UUID raidId, final UUID userId) {
        return this.participationRepository.saveAndFlush(Participation.builder()
                .id(UUID.randomUUID())
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build());
    }

    private RaidActor hostActor(final UUID userId) {
        return new RaidActor(userId, Set.of("ROLE_USER"), false);
    }

}
