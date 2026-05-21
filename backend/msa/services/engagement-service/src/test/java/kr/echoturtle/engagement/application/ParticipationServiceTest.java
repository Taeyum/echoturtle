package kr.echoturtle.engagement.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.application.event.ParticipationAppliedEvent;
import kr.echoturtle.engagement.application.event.ParticipationCompletedEvent;
import kr.echoturtle.engagement.application.event.ParticipationVerifiedEvent;
import kr.echoturtle.engagement.application.policy.PointPolicy;
import kr.echoturtle.engagement.domain.ActivityType;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.domain.TurtleStats;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.engagement.infrastructure.persistence.ActivityLogRepository;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ParticipationService 단위 테스트.
 *
 * <p>APPLY → VERIFIED → CANCELLED → REAPPLY 상태 전이와 정원 초과·중복 참여 방지 로직을 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ParticipationService 단위 테스트")
class ParticipationServiceTest {

    @Mock
    EngagementParticipationRepository participationRepository;

    @Mock
    RaidRepository raidRepository;

    @Mock
    UuidV7Generator uuidV7Generator;

    @Mock
    Clock systemClock;

    @Mock
    EngagementEventPublisher eventPublisher;

    @Mock
    HostQrTokenGenerator hostQrTokenGenerator;

    @Mock
    ActivityLogService activityLogService;

    @Mock
    ActivityLogRepository activityLogRepository;

    @Mock
    PointPolicy pointPolicy;

    @Mock
    TurtleStatsService turtleStatsService;

    @InjectMocks
    ParticipationService participationService;

    private static final UUID RAID_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID PART_ID = UUID.randomUUID();

    /** SCHEDULED 상태의 레이드 픽스처를 반환한다. */
    private static Raid scheduledRaid(final int capacity) {
        return Raid.builder()
                .id(RAID_ID)
                .raidType(RaidType.CITIZEN)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.SCHEDULED)
                .title("테스트 레이드")
                .capacity(capacity)
                .scheduledAt(OffsetDateTime.now().plusHours(4))
                .endAt(OffsetDateTime.now().plusHours(6))
                .build();
    }

    /** APPLIED 상태의 참여 픽스처를 반환한다. */
    private static EngagementParticipation appliedParticipation() {
        return EngagementParticipation.builder()
                .id(PART_ID)
                .raidId(RAID_ID)
                .userId(USER_ID)
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 참여 플로우")
    class HappyPath {

        @Test
        @DisplayName("apply — 신규 참여 신청 시 엔티티를 저장하고 ParticipationAppliedEvent 를 Outbox 에 저장한다")
        void apply_newParticipation_savesAndPublishesEvent() {
            // given
            final Raid raid = scheduledRaid(30);
            when(raidRepository.findByIdForUpdate(RAID_ID)).thenReturn(Optional.of(raid));
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, USER_ID)).thenReturn(Optional.empty());
            when(participationRepository.countByRaidIdAndStatusIn(eq(RAID_ID), any())).thenReturn(0L);
            when(uuidV7Generator.next()).thenReturn(PART_ID);
            when(participationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);

            // when
            final EngagementParticipation result =
                    participationService.apply(RAID_ID, USER_ID, ActorState.REGISTERED);

            // then
            assertThat(result.getRaidId()).isEqualTo(RAID_ID);
            assertThat(result.getUserId()).isEqualTo(USER_ID);
            assertThat(result.getStatus()).isEqualTo(ParticipationStatus.APPLIED);
            verify(participationRepository).save(any(EngagementParticipation.class));
            verify(eventPublisher).publish(any(ParticipationAppliedEvent.class));
        }

        @Test
        @DisplayName("verify — APPLIED → VERIFIED 상태 전이 후 ParticipationVerifiedEvent 를 Outbox 에 저장한다")
        void verify_applied_becomesVerifiedAndPublishesEvent() {
            // given
            final EngagementParticipation part = appliedParticipation();
            when(participationRepository.findByIdForUpdate(PART_ID)).thenReturn(Optional.of(part));
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);

            // when
            final EngagementParticipation result = participationService.verify(PART_ID, "hash-abc");

            // then
            assertThat(result.getStatus()).isEqualTo(ParticipationStatus.VERIFIED);
            assertThat(result.getQrTokenUsed()).isEqualTo("hash-abc");
            verify(eventPublisher).publish(any(ParticipationVerifiedEvent.class));
        }

        @Test
        @DisplayName("cancel — APPLIED 상태 참여를 CANCELLED 로 전이한다")
        void cancel_applied_becomesCancelled() {
            // given
            final EngagementParticipation part = appliedParticipation();
            when(participationRepository.findById(PART_ID)).thenReturn(Optional.of(part));
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);

            // when
            participationService.cancel(PART_ID, USER_ID);

            // then
            assertThat(part.getStatus()).isEqualTo(ParticipationStatus.CANCELLED);
        }

        @Test
        @DisplayName("completeAllVerified — VERIFIED 참여를 COMPLETED 로 전이하고 ParticipationCompletedEvent 를 Outbox 에 저장한다")
        void completeAllVerified_verifiedList_completesAndPublishesEvent() {
            // given
            final EngagementParticipation part = appliedParticipation();
            part.markVerified("hash", OffsetDateTime.now());
            when(participationRepository.findByRaidIdAndStatusIn(eq(RAID_ID), any()))
                    .thenReturn(List.of(part));
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);

            // when
            participationService.completeAllVerified(RAID_ID);

            // then
            assertThat(part.getStatus()).isEqualTo(ParticipationStatus.COMPLETED);
            verify(eventPublisher).publish(any(ParticipationCompletedEvent.class));
        }

        @Test
        @DisplayName("isActiveParticipant — APPLIED 참여자이면 true를 반환한다")
        void isActiveParticipant_applied_returnsTrue() {
            // given
            final EngagementParticipation part = appliedParticipation();
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, USER_ID))
                    .thenReturn(Optional.of(part));

            // when & then
            assertThat(participationService.isActiveParticipant(RAID_ID, USER_ID)).isTrue();
        }

        @Test
        @DisplayName("findByUserId — 사용자의 참여 이력을 페이지로 반환한다")
        void findByUserId_exists_returnsPage() {
            // given
            final Page<EngagementParticipation> page =
                    new PageImpl<>(List.of(appliedParticipation()));
            when(participationRepository.findByUserId(eq(USER_ID), any()))
                    .thenReturn(page);

            // when
            final Page<EngagementParticipation> result =
                    participationService.findByUserId(USER_ID, PageRequest.of(0, 10));

            // then
            assertThat(result.getTotalElements()).isEqualTo(1);
        }

        @Test
        @DisplayName("apply — REGISTERED 신규 신청 시 ActivityLog 에 earnedPoints=5 로 적재되고 awardEligibleBadges 가 호출된다")
        void apply_registered_recordsActivityLogWithReward() {
            // given
            final Raid raid = scheduledRaid(30);
            final TurtleStats stats = TurtleStats.builder().userId(USER_ID).build();
            stats.addPoints(5);
            when(raidRepository.findByIdForUpdate(RAID_ID)).thenReturn(Optional.of(raid));
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, USER_ID)).thenReturn(Optional.empty());
            when(participationRepository.countByRaidIdAndStatusIn(eq(RAID_ID), any())).thenReturn(0L);
            when(uuidV7Generator.next()).thenReturn(PART_ID);
            when(participationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);
            when(pointPolicy.participationApplyReward()).thenReturn(5);
            when(turtleStatsService.addPoints(USER_ID, 5)).thenReturn(stats);

            // when
            participationService.apply(RAID_ID, USER_ID, ActorState.REGISTERED);

            // then
            verify(activityLogService).record(
                    eq(USER_ID), eq(ActivityType.PARTICIPATION_APPLIED),
                    eq(RAID_ID), any(), any(), eq(5), any());
            verify(turtleStatsService).addPoints(USER_ID, 5);
            verify(turtleStatsService).awardEligibleBadges(USER_ID, stats.getTotalPoints(), RAID_ID);
        }

        @Test
        @DisplayName("apply — GUEST 신규 신청 시 ActivityLog 적재가 skip 된다 (BR-RAID-007)")
        void apply_guest_skipsActivityLogRecord() {
            // given
            final Raid raid = scheduledRaid(30);
            when(raidRepository.findByIdForUpdate(RAID_ID)).thenReturn(Optional.of(raid));
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, USER_ID)).thenReturn(Optional.empty());
            when(participationRepository.countByRaidIdAndStatusIn(eq(RAID_ID), any())).thenReturn(0L);
            when(uuidV7Generator.next()).thenReturn(PART_ID);
            when(participationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);

            // when
            participationService.apply(RAID_ID, USER_ID, ActorState.GUEST);

            // then
            org.mockito.Mockito.verifyNoInteractions(activityLogService);
            org.mockito.Mockito.verifyNoInteractions(pointPolicy);
            org.mockito.Mockito.verifyNoInteractions(turtleStatsService);
        }

        @Test
        @DisplayName("verify — REGISTERED 인증 시 ActivityLog 에 earnedPoints=20 으로 적재되고 awardEligibleBadges 가 호출된다")
        void verify_registered_recordsActivityLogWithReward() {
            // given
            final EngagementParticipation part = appliedParticipation();
            final TurtleStats stats = TurtleStats.builder().userId(USER_ID).build();
            stats.addPoints(20);
            when(participationRepository.findByIdForUpdate(PART_ID)).thenReturn(Optional.of(part));
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);
            when(pointPolicy.participationVerifyReward()).thenReturn(20);
            when(turtleStatsService.addPoints(USER_ID, 20)).thenReturn(stats);

            // when
            participationService.verify(PART_ID, "hash-abc");

            // then
            verify(activityLogService).record(
                    eq(USER_ID), eq(ActivityType.PARTICIPATION_VERIFIED),
                    eq(RAID_ID), any(), any(), eq(20), any());
            verify(turtleStatsService).addPoints(USER_ID, 20);
            verify(turtleStatsService).awardEligibleBadges(USER_ID, stats.getTotalPoints(), RAID_ID);
        }

        @Test
        @DisplayName("verify — GUEST 인증 시 ActivityLog 적재가 skip 된다 (BR-RAID-007)")
        void verify_guest_skipsActivityLogRecord() {
            // given
            final EngagementParticipation part = EngagementParticipation.builder()
                    .id(PART_ID)
                    .raidId(RAID_ID)
                    .userId(USER_ID)
                    .actorStateAtCreation(ActorState.GUEST)
                    .build();
            when(participationRepository.findByIdForUpdate(PART_ID)).thenReturn(Optional.of(part));
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);

            // when
            participationService.verify(PART_ID, "hash-abc");

            // then
            org.mockito.Mockito.verifyNoInteractions(activityLogService);
            org.mockito.Mockito.verifyNoInteractions(pointPolicy);
            org.mockito.Mockito.verifyNoInteractions(turtleStatsService);
        }

        @Test
        @DisplayName("apply — REGISTERED 신규 신청 시 reward=0 이면 turtle_stats 증분이 skip 된다 (가드)")
        void apply_registered_zeroReward_skipsTurtleStatsAddPoints() {
            // given
            final Raid raid = scheduledRaid(30);
            when(raidRepository.findByIdForUpdate(RAID_ID)).thenReturn(Optional.of(raid));
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, USER_ID)).thenReturn(Optional.empty());
            when(participationRepository.countByRaidIdAndStatusIn(eq(RAID_ID), any())).thenReturn(0L);
            when(uuidV7Generator.next()).thenReturn(PART_ID);
            when(participationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);
            when(pointPolicy.participationApplyReward()).thenReturn(0);

            // when
            participationService.apply(RAID_ID, USER_ID, ActorState.REGISTERED);

            // then
            verify(activityLogService).record(
                    eq(USER_ID), eq(ActivityType.PARTICIPATION_APPLIED),
                    eq(RAID_ID), any(), any(), eq(0), any());
            org.mockito.Mockito.verifyNoInteractions(turtleStatsService);
        }

        @Test
        @DisplayName("verify — REGISTERED 인증 시 reward=0 이면 turtle_stats 증분이 skip 된다 (가드)")
        void verify_registered_zeroReward_skipsTurtleStatsAddPoints() {
            // given
            final EngagementParticipation part = appliedParticipation();
            when(participationRepository.findByIdForUpdate(PART_ID)).thenReturn(Optional.of(part));
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);
            when(pointPolicy.participationVerifyReward()).thenReturn(0);

            // when
            participationService.verify(PART_ID, "hash-abc");

            // then
            verify(activityLogService).record(
                    eq(USER_ID), eq(ActivityType.PARTICIPATION_VERIFIED),
                    eq(RAID_ID), any(), any(), eq(0), any());
            org.mockito.Mockito.verifyNoInteractions(turtleStatsService);
        }
    }

    // ─── Edge Cases ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCases {

        @Test
        @DisplayName("apply — 취소 상태의 기존 참여가 있으면 reapply 처리하고 ParticipationAppliedEvent 를 Outbox 에 저장한다")
        void apply_cancelledExisting_reappliesAndPublishesEvent() {
            // given
            final Raid raid = scheduledRaid(30);
            final EngagementParticipation cancelled = appliedParticipation();
            cancelled.cancel(OffsetDateTime.now());

            when(raidRepository.findByIdForUpdate(RAID_ID)).thenReturn(Optional.of(raid));
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, USER_ID))
                    .thenReturn(Optional.of(cancelled));
            when(participationRepository.countByRaidIdAndStatusIn(eq(RAID_ID), any())).thenReturn(0L);
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);

            // when
            final EngagementParticipation result =
                    participationService.apply(RAID_ID, USER_ID, ActorState.REGISTERED);

            // then
            assertThat(result.getStatus()).isEqualTo(ParticipationStatus.APPLIED);
            assertThat(result.getCancelledAt()).isNull();
            verify(eventPublisher).publish(any(ParticipationAppliedEvent.class));
        }

        @Test
        @DisplayName("isActiveParticipant — CANCELLED 상태 참여자이면 false를 반환한다")
        void isActiveParticipant_cancelled_returnsFalse() {
            // given
            final EngagementParticipation cancelled = appliedParticipation();
            cancelled.cancel(OffsetDateTime.now());
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, USER_ID))
                    .thenReturn(Optional.of(cancelled));

            // when & then
            assertThat(participationService.isActiveParticipant(RAID_ID, USER_ID)).isFalse();
        }

        @Test
        @DisplayName("isActiveParticipant — 참여 이력이 없으면 false를 반환한다")
        void isActiveParticipant_notFound_returnsFalse() {
            // given
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, USER_ID))
                    .thenReturn(Optional.empty());

            // when & then
            assertThat(participationService.isActiveParticipant(RAID_ID, USER_ID)).isFalse();
        }
    }

    // ─── Negative Tests ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 예외 상황")
    class NegativeTests {

        @Test
        @DisplayName("apply — raidId가 null이면 NullPointerException을 던진다")
        void apply_nullRaidId_throwsNpe() {
            assertThatThrownBy(() ->
                    participationService.apply(null, USER_ID, ActorState.REGISTERED))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("apply — 존재하지 않는 레이드면 BusinessException(RAID_NOT_FOUND)을 던진다")
        void apply_raidNotFound_throwsBusinessException() {
            // given
            when(raidRepository.findByIdForUpdate(RAID_ID)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() ->
                    participationService.apply(RAID_ID, USER_ID, ActorState.REGISTERED))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.RAID_NOT_FOUND));
        }

        @Test
        @DisplayName("apply — 레이드 상태가 COMPLETED이면 BusinessException(RAID_NOT_OPEN)을 던진다")
        void apply_raidNotScheduled_throwsRaidNotOpen() {
            // given
            final Raid completedRaid = Raid.builder()
                    .id(RAID_ID)
                    .raidType(RaidType.CITIZEN)
                    .status(RaidStatus.COMPLETED)
                    .title("완료된 레이드")
                    .capacity(30)
                    .scheduledAt(OffsetDateTime.now().minusHours(3))
                    .endAt(OffsetDateTime.now().minusHours(1))
                    .build();
            when(raidRepository.findByIdForUpdate(RAID_ID)).thenReturn(Optional.of(completedRaid));

            // when & then
            assertThatThrownBy(() ->
                    participationService.apply(RAID_ID, USER_ID, ActorState.REGISTERED))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.RAID_NOT_OPEN));
        }

        @Test
        @DisplayName("apply — 정원이 초과되면 BusinessException(CAPACITY_EXCEEDED)을 던진다")
        void apply_capacityExceeded_throwsBusinessException() {
            // given
            final Raid raid = scheduledRaid(1);
            when(raidRepository.findByIdForUpdate(RAID_ID)).thenReturn(Optional.of(raid));
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, USER_ID)).thenReturn(Optional.empty());
            when(participationRepository.countByRaidIdAndStatusIn(eq(RAID_ID), any())).thenReturn(1L);

            // when & then
            assertThatThrownBy(() ->
                    participationService.apply(RAID_ID, USER_ID, ActorState.REGISTERED))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.CAPACITY_EXCEEDED));
        }

        @Test
        @DisplayName("apply — 이미 APPLIED 상태 참여가 있으면 BusinessException(DUPLICATE_PARTICIPATION)을 던진다")
        void apply_duplicateApplied_throwsBusinessException() {
            // given
            final Raid raid = scheduledRaid(30);
            final EngagementParticipation existing = appliedParticipation();
            when(raidRepository.findByIdForUpdate(RAID_ID)).thenReturn(Optional.of(raid));
            when(participationRepository.findByRaidIdAndUserId(RAID_ID, USER_ID))
                    .thenReturn(Optional.of(existing));

            // when & then
            assertThatThrownBy(() ->
                    participationService.apply(RAID_ID, USER_ID, ActorState.REGISTERED))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.DUPLICATE_PARTICIPATION));
        }

        @Test
        @DisplayName("cancel — 이미 CANCELLED 상태에서 재취소 시 BusinessException(INVALID_PARTICIPATION_STATE)을 던진다")
        void cancel_alreadyCancelled_throwsInvalidParticipationState() {
            // given
            final EngagementParticipation cancelled = appliedParticipation();
            cancelled.cancel(OffsetDateTime.now());
            when(participationRepository.findById(PART_ID)).thenReturn(Optional.of(cancelled));
            when(systemClock.instant()).thenReturn(java.time.Instant.now());
            when(systemClock.getZone()).thenReturn(java.time.ZoneOffset.UTC);

            // when & then
            assertThatThrownBy(() ->
                    participationService.cancel(PART_ID, USER_ID))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.INVALID_PARTICIPATION_STATE));
        }
    }

    // ─── verifyByRawToken 보상 chain ───────────────────────────────────────────

    @Nested
    @DisplayName("verifyByRawToken: 외부 path QR 인증 후 보상 chain 정합화")
    class VerifyByRawTokenRewardChain {

        private static final String RAW_TOKEN = "test-raw-qr-token";
        private static final String EXPECTED_HASH = "expected-sha256-hash";

        private Raid activeRaidWithHash() {
            final Raid raid = Raid.builder()
                    .id(RAID_ID)
                    .raidType(RaidType.CITIZEN)
                    .creatorId(UUID.randomUUID())
                    .status(RaidStatus.ACTIVE)
                    .title("ACTIVE raid")
                    .capacity(30)
                    .scheduledAt(OffsetDateTime.now().minusHours(1))
                    .endAt(OffsetDateTime.now().plusHours(1))
                    .build();
            final OffsetDateTime now = OffsetDateTime.now();
            raid.issueActiveQrTokenHash(EXPECTED_HASH, "/qr/url", now.minusMinutes(1), now.plusMinutes(10));
            return raid;
        }

        @Test
        @DisplayName("REGISTERED 본인 verify 시 ActivityLog 적재 + addPoints + awardEligibleBadges 가 호출된다 (보상 chain 복구)")
        void verifyByRawToken_registered_invokesRewardChain() {
            // given
            final EngagementParticipation part = appliedParticipation();
            final Raid raid = activeRaidWithHash();
            final TurtleStats stats = TurtleStats.builder().userId(USER_ID).build();
            stats.addPoints(20);

            when(participationRepository.findByIdForUpdate(PART_ID)).thenReturn(Optional.of(part));
            when(raidRepository.findById(RAID_ID)).thenReturn(Optional.of(raid));
            when(hostQrTokenGenerator.hashToken(RAW_TOKEN)).thenReturn(EXPECTED_HASH);
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);
            when(pointPolicy.participationVerifyReward()).thenReturn(20);
            when(turtleStatsService.addPoints(USER_ID, 20)).thenReturn(stats);

            // when
            participationService.verifyByRawToken(PART_ID, USER_ID, RAW_TOKEN);

            // then
            verify(activityLogService).record(
                    eq(USER_ID), eq(ActivityType.PARTICIPATION_VERIFIED),
                    eq(RAID_ID), any(), any(), eq(20), any());
            verify(turtleStatsService).addPoints(USER_ID, 20);
            verify(turtleStatsService).awardEligibleBadges(USER_ID, stats.getTotalPoints(), RAID_ID);
        }

        @Test
        @DisplayName("GUEST 인증 시 ActivityLog 적재 + 포인트 적립 모두 skip 된다 (BR-RAID-007)")
        void verifyByRawToken_guest_skipsRewardChain() {
            // given
            final EngagementParticipation part = EngagementParticipation.builder()
                    .id(PART_ID)
                    .raidId(RAID_ID)
                    .userId(USER_ID)
                    .actorStateAtCreation(ActorState.GUEST)
                    .build();
            final Raid raid = activeRaidWithHash();

            when(participationRepository.findByIdForUpdate(PART_ID)).thenReturn(Optional.of(part));
            when(raidRepository.findById(RAID_ID)).thenReturn(Optional.of(raid));
            when(hostQrTokenGenerator.hashToken(RAW_TOKEN)).thenReturn(EXPECTED_HASH);
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);

            // when
            participationService.verifyByRawToken(PART_ID, USER_ID, RAW_TOKEN);

            // then
            org.mockito.Mockito.verifyNoInteractions(activityLogService);
            org.mockito.Mockito.verifyNoInteractions(pointPolicy);
            org.mockito.Mockito.verifyNoInteractions(turtleStatsService);
        }

        @Test
        @DisplayName("REGISTERED + reward=0 이면 ActivityLog 는 적재되지만 turtle_stats 증분이 skip 된다 (정책 가드)")
        void verifyByRawToken_registered_zeroReward_skipsTurtleStatsAddPoints() {
            // given
            final EngagementParticipation part = appliedParticipation();
            final Raid raid = activeRaidWithHash();

            when(participationRepository.findByIdForUpdate(PART_ID)).thenReturn(Optional.of(part));
            when(raidRepository.findById(RAID_ID)).thenReturn(Optional.of(raid));
            when(hostQrTokenGenerator.hashToken(RAW_TOKEN)).thenReturn(EXPECTED_HASH);
            when(systemClock.instant()).thenReturn(Instant.now());
            when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);
            when(pointPolicy.participationVerifyReward()).thenReturn(0);

            // when
            participationService.verifyByRawToken(PART_ID, USER_ID, RAW_TOKEN);

            // then
            verify(activityLogService).record(
                    eq(USER_ID), eq(ActivityType.PARTICIPATION_VERIFIED),
                    eq(RAID_ID), any(), any(), eq(0), any());
            org.mockito.Mockito.verifyNoInteractions(turtleStatsService);
        }

        @Test
        @DisplayName("hash mismatch 면 QR_TOKEN_INVALID 를 던지고 보상 chain 도 호출되지 않는다")
        void verifyByRawToken_hashMismatch_throwsQrTokenInvalid() {
            // given
            final EngagementParticipation part = appliedParticipation();
            final Raid raid = activeRaidWithHash();

            when(participationRepository.findByIdForUpdate(PART_ID)).thenReturn(Optional.of(part));
            when(raidRepository.findById(RAID_ID)).thenReturn(Optional.of(raid));
            when(hostQrTokenGenerator.hashToken(RAW_TOKEN)).thenReturn("wrong-hash");

            // when & then
            assertThatThrownBy(() ->
                    participationService.verifyByRawToken(PART_ID, USER_ID, RAW_TOKEN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.QR_TOKEN_INVALID));
            org.mockito.Mockito.verifyNoInteractions(activityLogService);
            org.mockito.Mockito.verifyNoInteractions(pointPolicy);
            org.mockito.Mockito.verifyNoInteractions(turtleStatsService);
        }
    }
}
