package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.persistence.UuidV7Generator;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.ActivityLog;
import kr.echoturtle.monolithicapp.engagement.domain.ActivityType;
import kr.echoturtle.monolithicapp.engagement.domain.Participation;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.domain.Raid;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.MyParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.dto.PageResponse;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.dto.QrVerifyRequest;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.ParticipationRepository;
import kr.echoturtle.monolithicapp.engagement.infrastructure.persistence.RaidRepository;
import kr.echoturtle.monolithicapp.notification.application.port.NotificationProducerPort;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class ParticipationServiceTest {

    @Mock
    private ParticipationRepository participationRepository;

    @Mock
    private RaidRepository raidRepository;

    @Mock
    private ActivityLogRepository activityLogRepository;

    @Mock
    private UserService userService;

    @Mock
    private UuidV7Generator uuidV7Generator;

    @Mock
    private ApplicationEventPublisher events;

    @Mock
    private TransactionTemplate transactionTemplate;

    @Mock
    private NotificationProducerPort notificationProducerPort;

    @Mock
    private TurtleExperienceService turtleExperienceService;

    @Mock
    private Clock systemClock;

    @Mock
    private QrTokenHasher qrTokenHasher;

    @InjectMocks
    private ParticipationService participationService;

    @Test
    @DisplayName("내 참여 이력은 레이드 정보를 배치 조회로 조합한다")
    void findMyParticipations_usesBatchRaidLookup() {
        final UUID userId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        final Participation participation = Participation.builder()
                .id(UUID.randomUUID())
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.OFFICIAL)
                .title("공식 레이드")
                .scheduledAt(OffsetDateTime.parse("2026-04-25T10:00:00Z"))
                .build();
        given(this.participationRepository.findByUserId(userId, PageRequest.of(0, 20)))
                .willReturn(new PageImpl<>(List.of(participation), PageRequest.of(0, 20), 1));
        given(this.raidRepository.findAllById(List.of(raidId))).willReturn(List.of(raid));

        final PageResponse<MyParticipationResponse> response =
                this.participationService.findMyParticipations(userId, null, PageRequest.of(0, 20));

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).raid().raidId()).isEqualTo(raidId);
        then(this.raidRepository).should().findAllById(anyIterable());
    }

    @Test
    @DisplayName("내 참여 이력은 신청/QR 경험치를 합산해서 반환한다")
    void findMyParticipations_returnsAggregatedEarnedPoints() {
        final UUID userId = UUID.randomUUID();
        final UUID raidId = UUID.randomUUID();
        final UUID participationId = UUID.randomUUID();
        final Participation participation = Participation.builder()
                .id(participationId)
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        participation.markVerified("token", OffsetDateTime.parse("2026-05-01T01:00:00Z"));
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .title("경험치 이력")
                .scheduledAt(OffsetDateTime.parse("2026-05-01T00:00:00Z"))
                .build();
        final ActivityLog applyLog = ActivityLog.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .activityType(ActivityType.PARTICIPATION_APPLIED)
                .refId(participationId)
                .earnedPoints(5)
                .description("참여 신청 보상")
                .occurredAt(OffsetDateTime.parse("2026-05-01T00:00:00Z"))
                .build();
        final ActivityLog verifyLog = ActivityLog.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .activityType(ActivityType.PARTICIPATION_VERIFIED)
                .refId(participationId)
                .earnedPoints(20)
                .description("QR 인증 완료 보상")
                .occurredAt(OffsetDateTime.parse("2026-05-01T01:00:00Z"))
                .build();

        given(this.participationRepository.findByUserId(userId, PageRequest.of(0, 20)))
                .willReturn(new PageImpl<>(List.of(participation), PageRequest.of(0, 20), 1));
        given(this.raidRepository.findAllById(List.of(raidId))).willReturn(List.of(raid));
        given(this.activityLogRepository.findByUserIdAndRefIdInAndActivityTypeIn(
                userId,
                List.of(participationId),
                List.of(ActivityType.PARTICIPATION_APPLIED, ActivityType.PARTICIPATION_VERIFIED)
        )).willReturn(List.of(applyLog, verifyLog));

        final PageResponse<MyParticipationResponse> response =
                this.participationService.findMyParticipations(userId, null, PageRequest.of(0, 20));

        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).earnedPoints()).isEqualTo(25);
        assertThat(response.content().get(0).description()).isEqualTo("참여 신청 + QR 인증 보상 지급");
    }

    @Test
    @DisplayName("신규 REGISTERED 참여 신청은 경험치 보상을 지급한다")
    void apply_awardsExperienceForNewRegisteredParticipation() {
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final UUID participationId = UUID.randomUUID();
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.SCHEDULED)
                .title("시민 클린업")
                .scheduledAt(OffsetDateTime.now().plusDays(1))
                .build();
        final Participation saved = Participation.builder()
                .id(participationId)
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        final UserResponse user = new UserResponse(
                userId, "REGISTERED", "USER", null, "user@example.com", "tester",
                Instant.now(), null, Instant.now(), OffsetDateTime.now()
        );

        given(this.userService.findById(userId)).willReturn(user);
        given(this.uuidV7Generator.next()).willReturn(participationId);
        given(this.transactionTemplate.execute(any())).willAnswer(invocation -> invocation.<org.springframework.transaction.support.TransactionCallback<Participation>>getArgument(0)
                .doInTransaction(null));
        given(this.raidRepository.findByIdForUpdate(raidId)).willReturn(java.util.Optional.of(raid));
        given(this.participationRepository.findByRaidIdAndUserId(raidId, userId)).willReturn(java.util.Optional.empty());
        given(this.participationRepository.countByRaidIdAndStatusIn(any(), any())).willReturn(0L);
        given(this.participationRepository.saveAndFlush(any(Participation.class))).willReturn(saved);

        final ParticipationResponse response = this.participationService.apply(raidId, userId);

        assertThat(response.id()).isEqualTo(participationId);
        then(this.turtleExperienceService).should().awardParticipationApplied(
                participationId, raidId, userId, ActorState.REGISTERED
        );
    }

    @Test
    @DisplayName("취소 후 재신청은 경험치 보상을 다시 지급하지 않는다")
    void apply_doesNotAwardExperienceForReapply() {
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final Participation existing = Participation.builder()
                .id(UUID.randomUUID())
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        existing.cancel(OffsetDateTime.now());
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.SCHEDULED)
                .title("재신청 테스트")
                .scheduledAt(OffsetDateTime.now().plusDays(1))
                .build();
        final UserResponse user = new UserResponse(
                userId, "REGISTERED", "USER", null, "user@example.com", "tester",
                Instant.now(), null, Instant.now(), OffsetDateTime.now()
        );

        given(this.userService.findById(userId)).willReturn(user);
        given(this.transactionTemplate.execute(any())).willAnswer(invocation -> invocation.<org.springframework.transaction.support.TransactionCallback<Participation>>getArgument(0)
                .doInTransaction(null));
        given(this.raidRepository.findByIdForUpdate(raidId)).willReturn(java.util.Optional.of(raid));
        given(this.participationRepository.findByRaidIdAndUserId(raidId, userId)).willReturn(java.util.Optional.of(existing));

        final ParticipationResponse response = this.participationService.apply(raidId, userId);

        assertThat(response.status()).isEqualTo(ParticipationStatus.APPLIED);
        then(this.turtleExperienceService).should(never()).awardParticipationApplied(any(), any(), any(), any());
    }

    @Test
    @DisplayName("REGISTERED QR 인증 완료는 경험치 보상을 지급한다")
    void verify_awardsExperienceForRegisteredParticipation() {
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final UUID participationId = UUID.randomUUID();
        final Participation participation = Participation.builder()
                .id(participationId)
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.ACTIVE)
                .title("QR 테스트")
                .scheduledAt(OffsetDateTime.now().minusHours(1))
                .build();
        final Instant verifiedInstant = Instant.parse("2026-05-02T00:00:00Z");
        final OffsetDateTime issuedAt = OffsetDateTime.ofInstant(verifiedInstant, ZoneOffset.UTC).minusMinutes(1);
        raid.issueActiveQrTokenHash(
                "active-token-hash",
                issuedAt,
                issuedAt.plusMinutes(30)
        );
        final UserResponse user = new UserResponse(
                userId, "REGISTERED", "USER", null, "user@example.com", "tester",
                Instant.now(), null, Instant.now(), OffsetDateTime.now()
        );
        final QrVerifyRequest request = new QrVerifyRequest("active-token");

        given(this.participationRepository.findByIdForUpdate(participationId)).willReturn(java.util.Optional.of(participation));
        given(this.raidRepository.findById(raidId)).willReturn(java.util.Optional.of(raid));
        given(this.qrTokenHasher.hash("active-token")).willReturn("active-token-hash");
        given(this.participationRepository.save(any(Participation.class))).willReturn(participation);
        given(this.userService.findById(userId)).willReturn(user);
        given(this.systemClock.instant()).willReturn(verifiedInstant);
        given(this.systemClock.getZone()).willReturn(ZoneOffset.UTC);
        given(this.qrTokenHasher.matches("active-token", "active-token-hash")).willReturn(true);

        final ParticipationResponse response = this.participationService.verify(participationId, request, userId);

        assertThat(response.status()).isEqualTo(ParticipationStatus.VERIFIED);
        assertThat(participation.getQrTokenUsed()).isEqualTo("active-token-hash");
        then(this.turtleExperienceService).should().awardParticipationVerified(
                participationId, raidId, userId, ActorState.REGISTERED
        );
    }

    @Test
    @DisplayName("QR 인증은 참여자 본인만 수행할 수 있다")
    void verify_rejectsDifferentActor() {
        final UUID participationId = UUID.randomUUID();
        final UUID ownerId = UUID.randomUUID();
        final Participation participation = Participation.builder()
                .id(participationId)
                .raidId(UUID.randomUUID())
                .userId(ownerId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();

        given(this.participationRepository.findByIdForUpdate(participationId))
                .willReturn(java.util.Optional.of(participation));

        assertThatThrownBy(() -> this.participationService.verify(
                participationId,
                new QrVerifyRequest("active-token"),
                UUID.randomUUID()
        )).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("레이드 종료 시각이 지나면 QR TTL이 남아도 인증을 거부한다")
    void verify_rejectsExpiredRaid() {
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final UUID participationId = UUID.randomUUID();
        final Instant now = Instant.parse("2026-05-02T00:00:00Z");
        final Participation participation = Participation.builder()
                .id(participationId)
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.ACTIVE)
                .title("만료 레이드")
                .scheduledAt(OffsetDateTime.ofInstant(now, ZoneOffset.UTC).minusHours(2))
                .endAt(OffsetDateTime.ofInstant(now, ZoneOffset.UTC).minusMinutes(1))
                .build();
        raid.issueActiveQrTokenHash(
                "active-token-hash",
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC).minusMinutes(5),
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC).plusMinutes(10)
        );

        given(this.participationRepository.findByIdForUpdate(participationId))
                .willReturn(java.util.Optional.of(participation));
        given(this.raidRepository.findById(raidId)).willReturn(java.util.Optional.of(raid));
        given(this.systemClock.instant()).willReturn(now);
        given(this.systemClock.getZone()).willReturn(ZoneOffset.UTC);

        assertThatThrownBy(() -> this.participationService.verify(
                participationId,
                new QrVerifyRequest("active-token"),
                userId
        )).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("활성 QR TTL이 만료되면 인증을 거부한다")
    void verify_rejectsExpiredQrSession() {
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final UUID participationId = UUID.randomUUID();
        final Instant now = Instant.parse("2026-05-02T00:00:00Z");
        final Participation participation = Participation.builder()
                .id(participationId)
                .raidId(raidId)
                .userId(userId)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
        final Raid raid = Raid.builder()
                .id(raidId)
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.ACTIVE)
                .title("QR 만료 레이드")
                .scheduledAt(OffsetDateTime.ofInstant(now, ZoneOffset.UTC).minusHours(2))
                .endAt(OffsetDateTime.ofInstant(now, ZoneOffset.UTC).plusMinutes(30))
                .build();
        raid.issueActiveQrTokenHash(
                "active-token-hash",
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC).minusMinutes(40),
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC).minusMinutes(10)
        );

        given(this.participationRepository.findByIdForUpdate(participationId))
                .willReturn(java.util.Optional.of(participation));
        given(this.raidRepository.findById(raidId)).willReturn(java.util.Optional.of(raid));
        given(this.systemClock.instant()).willReturn(now);
        given(this.systemClock.getZone()).willReturn(ZoneOffset.UTC);

        assertThatThrownBy(() -> this.participationService.verify(
                participationId,
                new QrVerifyRequest("active-token"),
                userId
        )).isInstanceOf(BusinessException.class);
    }
}
