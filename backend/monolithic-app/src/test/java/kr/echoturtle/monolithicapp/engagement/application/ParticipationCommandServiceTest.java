package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class ParticipationCommandServiceTest {

    private static final Instant NOW = Instant.parse("2026-05-02T00:00:00Z");

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private UserService userService;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private TurtleExperienceService turtleExperienceService;

    private ParticipationApplyTransactionService participationApplyTransactionService;

    private ParticipationCommandService participationCommandService;

    @BeforeEach
    void setUp() {
        this.participationApplyTransactionService = new ParticipationApplyTransactionService(
                this.participationRepository,
                this.raidRepository,
                this.uuidV7Generator
        );
        this.participationCommandService = new ParticipationCommandService(
                this.userService,
                this.participationApplyTransactionService,
                this.turtleExperienceService,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    @DisplayName("신규 REGISTERED 참여 신청은 신청 보상을 지급한다")
    void apply_awardsExperienceForNewRegisteredParticipation() {
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final UUID participationId = UUID.randomUUID();
        final Participation saved = participation(participationId, raidId, userId, ActorState.REGISTERED);

        given(this.userService.findById(userId)).willReturn(registeredUser(userId));
        given(this.raidRepository.findByIdForUpdate(raidId)).willReturn(Optional.of(openRaid(raidId)));
        given(this.participationRepository.findByRaidIdAndUserId(raidId, userId)).willReturn(Optional.empty());
        given(this.participationRepository.countByRaidIdAndStatusIn(any(), any())).willReturn(0L);
        given(this.uuidV7Generator.next()).willReturn(participationId);
        given(this.participationRepository.saveAndFlush(any(Participation.class))).willReturn(saved);

        final ParticipationResponse response = this.participationCommandService.apply(raidId, userId);

        assertThat(response.id()).isEqualTo(participationId);
        then(this.turtleExperienceService).should().awardParticipationApplied(
                participationId, raidId, userId, ActorState.REGISTERED);
    }

    @Test
    @DisplayName("취소 후 재신청은 신청 상태만 복구하고 신청 보상을 다시 지급하지 않는다")
    void apply_reapplyCancelledParticipationDoesNotAwardAgain() {
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final Participation existing = participation(UUID.randomUUID(), raidId, userId, ActorState.REGISTERED);
        existing.cancel(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusHours(1));

        given(this.userService.findById(userId)).willReturn(registeredUser(userId));
        given(this.raidRepository.findByIdForUpdate(raidId)).willReturn(Optional.of(openRaid(raidId)));
        given(this.participationRepository.findByRaidIdAndUserId(raidId, userId)).willReturn(Optional.of(existing));

        final ParticipationResponse response = this.participationCommandService.apply(raidId, userId);

        assertThat(response.status()).isEqualTo(ParticipationStatus.APPLIED);
        assertThat(existing.getCancelledAt()).isNull();
        then(this.turtleExperienceService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("COMPLETED 참여는 재신청할 수 없다")
    void apply_rejectsCompletedParticipationReapply() {
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final Participation existing = participation(UUID.randomUUID(), raidId, userId, ActorState.REGISTERED);
        existing.markVerified("qr-hash", OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusMinutes(10));
        existing.markCompleted(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).minusMinutes(1));

        given(this.userService.findById(userId)).willReturn(registeredUser(userId));
        given(this.raidRepository.findByIdForUpdate(raidId)).willReturn(Optional.of(openRaid(raidId)));
        given(this.participationRepository.findByRaidIdAndUserId(raidId, userId)).willReturn(Optional.of(existing));

        assertThatThrownBy(() -> this.participationCommandService.apply(raidId, userId))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(EngagementErrorCode.PARTICIPATION_ALREADY_COMPLETED_FOR_REAPPLY));
    }

    @Test
    @DisplayName("동시 삽입 경합은 기존 참여를 반환하고 신청 보상을 지급하지 않는다")
    void apply_returnsExistingParticipationOnDuplicateInsertRace() {
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final UUID participationId = UUID.randomUUID();
        final Participation duplicated = participation(participationId, raidId, userId, ActorState.REGISTERED);

        given(this.userService.findById(userId)).willReturn(registeredUser(userId));
        given(this.raidRepository.findByIdForUpdate(raidId)).willReturn(Optional.of(openRaid(raidId)));
        given(this.participationRepository.findByRaidIdAndUserId(raidId, userId))
                .willReturn(Optional.empty(), Optional.of(duplicated));
        given(this.participationRepository.countByRaidIdAndStatusIn(any(), any())).willReturn(0L);
        given(this.uuidV7Generator.next()).willReturn(UUID.randomUUID());
        given(this.participationRepository.saveAndFlush(any(Participation.class)))
                .willThrow(new DataIntegrityViolationException("duplicate"));

        final ParticipationResponse response = this.participationCommandService.apply(raidId, userId);

        assertThat(response.id()).isEqualTo(participationId);
        then(this.turtleExperienceService).shouldHaveNoInteractions();
    }

    private Raid openRaid(final UUID raidId) {
        return Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.SCHEDULED)
                .title("open raid")
                .scheduledAt(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC).plusDays(1))
                .build();
    }

    private Participation participation(
            final UUID participationId,
            final UUID raidId,
            final UUID userId,
            final ActorState actorState) {
        return Participation.builder()
                .id(participationId)
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(actorState)
                .build();
    }

    private UserResponse registeredUser(final UUID userId) {
        return new UserResponse(
                userId,
                "REGISTERED",
                "USER",
                null,
                "user@example.com",
                "tester",
                null,
                NOW,
                null,
                NOW,
                OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC)
        );
    }
}
