package kr.echoturtle.engagement.application;

import kr.echoturtle.common.domain.UuidV7Generator;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.engagement.application.dto.HostQrSessionResponse;
import kr.echoturtle.engagement.application.event.RaidActivatedEvent;
import kr.echoturtle.engagement.application.event.RaidCancelledEvent;
import kr.echoturtle.engagement.application.event.RaidCompletedEvent;
import kr.echoturtle.engagement.application.event.RaidCreatedEvent;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RaidService 단위 테스트.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RaidService 단위 테스트")
class RaidServiceTest {

    private static final String TEST_FRONTEND_BASE_URL = "http://localhost:5173";

    @Mock
    RaidRepository raidRepository;

    @Mock
    EngagementParticipationRepository participationRepository;

    @Mock
    UuidV7Generator uuidV7Generator;

    @Mock
    Clock systemClock;

    @Mock
    EngagementEventPublisher eventPublisher;

    @Mock
    org.springframework.context.ApplicationEventPublisher applicationEventPublisher;

    @Mock
    HostQrTokenGenerator hostQrTokenGenerator;

    @Mock
    ParticipationService participationService;

    @InjectMocks
    RaidService raidService;

    @BeforeEach
    void injectFrontendBaseUrl() {
        ReflectionTestUtils.setField(this.raidService, "frontendBaseUrl", TEST_FRONTEND_BASE_URL);
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 조회 및 생성")
    class HappyPath {

        @Test
        @DisplayName("findById — 존재하는 레이드를 반환한다")
        void findById_existingRaid_returnsRaid() {
            // given
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED);
            when(raidRepository.findById(raidId)).thenReturn(Optional.of(raid));

            // when
            final Raid result = raidService.findById(raidId);

            // then
            assertThat(result.getId()).isEqualTo(raidId);
        }

        @Test
        @DisplayName("createCitizenRaid — 시민 레이드를 저장하고 RaidCreatedEvent 를 Outbox 에 저장한다 + host 자동 참여 신청")
        void createCitizenRaid_validArgs_savesAndPublishesEvent() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final UUID newId = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(newId);
            when(raidRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(systemClock.instant()).thenReturn(java.time.Instant.now());
            when(systemClock.getZone()).thenReturn(java.time.ZoneOffset.UTC);
            final OffsetDateTime scheduledAt = OffsetDateTime.now().plusHours(4);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);

            // when
            final Raid result = raidService.createCitizenRaid(
                    creatorId, "제목", null, null, null, null, 30, scheduledAt, endAt,
                    ActorState.REGISTERED);

            // then
            assertThat(result.getId()).isEqualTo(newId);
            assertThat(result.getRaidType()).isEqualTo(RaidType.CITIZEN);
            assertThat(result.getCreatorId()).isEqualTo(creatorId);
            verify(raidRepository).save(any(Raid.class));
            verify(eventPublisher).publish(any(RaidCreatedEvent.class));
            verify(participationService).apply(eq(newId), eq(creatorId), eq(ActorState.REGISTERED));
        }

        @Test
        @DisplayName("createOfficialRaid — 공식 레이드를 저장하고 RaidCreatedEvent 를 Outbox 에 저장한다")
        void createOfficialRaid_validArgs_savesAndPublishesEvent() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final UUID newId = UUID.randomUUID();
            when(uuidV7Generator.next()).thenReturn(newId);
            when(raidRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(systemClock.instant()).thenReturn(java.time.Instant.now());
            when(systemClock.getZone()).thenReturn(java.time.ZoneOffset.UTC);
            final OffsetDateTime scheduledAt = OffsetDateTime.now().plusHours(4);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);

            // when
            final Raid result = raidService.createOfficialRaid(
                    creatorId, "공식", null, null, null, null, 50, scheduledAt, endAt);

            // then
            assertThat(result.getRaidType()).isEqualTo(RaidType.OFFICIAL);
            assertThat(result.getStatus()).isEqualTo(RaidStatus.SCHEDULED);
            verify(eventPublisher).publish(any(RaidCreatedEvent.class));
        }

        @Test
        @DisplayName("findCompletedById — COMPLETED CITIZEN 레이드를 반환한다")
        void findCompletedById_completedCitizen_returns() {
            // given
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.COMPLETED);
            when(raidRepository.findById(raidId)).thenReturn(Optional.of(raid));

            // when
            final Raid result = raidService.findCompletedById(raidId, RaidType.CITIZEN);

            // then
            assertThat(result.getStatus()).isEqualTo(RaidStatus.COMPLETED);
        }
    }

    // ─── Edge Cases ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 조건")
    class EdgeCases {

        @Test
        @DisplayName("createCitizenRaid — capacity null 이면 기본값 30 이 적용된다")
        void createCitizenRaid_nullCapacity_defaultsTo30() {
            // given
            when(uuidV7Generator.next()).thenReturn(UUID.randomUUID());
            when(raidRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(systemClock.instant()).thenReturn(java.time.Instant.now());
            when(systemClock.getZone()).thenReturn(java.time.ZoneOffset.UTC);
            final OffsetDateTime scheduledAt = OffsetDateTime.now().plusHours(4);
            final OffsetDateTime endAt = scheduledAt.plusHours(2);

            // when
            final Raid result = raidService.createCitizenRaid(
                    UUID.randomUUID(), "제목", null, null, null, null, null, scheduledAt, endAt,
                    ActorState.REGISTERED);

            // then
            assertThat(result.getCapacity()).isEqualTo(30);
        }

        @Test
        @DisplayName("activateRaid — SCHEDULED 레이드를 활성화하고 RaidActivatedEvent 를 Outbox 에 저장한다")
        void activateRaid_scheduled_activatesAndPublishesEvent() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(10);
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED, creatorId, scheduledAt);
            when(raidRepository.findByIdForUpdate(raidId)).thenReturn(Optional.of(raid));
            when(systemClock.instant()).thenReturn(java.time.Instant.now());
            when(systemClock.getZone()).thenReturn(java.time.ZoneOffset.UTC);

            // when
            final Raid result = raidService.activateRaid(raidId, creatorId);

            // then
            assertThat(result.getStatus()).isEqualTo(RaidStatus.ACTIVE);
            verify(eventPublisher).publish(any(RaidActivatedEvent.class));
        }

        @Test
        @DisplayName("cancelRaid — 소유자가 SCHEDULED 레이드를 취소하고 APPLIED+VERIFIED 참여자 목록을 RaidCancelledEvent 에 담아 Outbox 에 저장한다")
        void cancelRaid_owner_canCancelAtTrue_cancelsAndPublishesEventWithParticipants() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final UUID participantA = UUID.randomUUID();
            final UUID participantB = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED, creatorId,
                    OffsetDateTime.now().plusHours(5));
            when(raidRepository.findById(raidId)).thenReturn(Optional.of(raid));
            when(systemClock.instant()).thenReturn(java.time.Instant.now());
            when(systemClock.getZone()).thenReturn(java.time.ZoneOffset.UTC);

            final EngagementParticipation participation1 = mock(EngagementParticipation.class);
            final EngagementParticipation participation2 = mock(EngagementParticipation.class);
            when(participation1.getUserId()).thenReturn(participantA);
            when(participation2.getUserId()).thenReturn(participantB);
            when(participationRepository.findByRaidIdAndStatusIn(
                    eq(raidId),
                    eq(List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED))))
                    .thenReturn(List.of(participation1, participation2));

            // when
            raidService.cancelRaid(raidId, creatorId);

            // then
            assertThat(raid.getStatus()).isEqualTo(RaidStatus.CANCELLED);
            final ArgumentCaptor<RaidCancelledEvent> eventCaptor =
                    ArgumentCaptor.forClass(RaidCancelledEvent.class);
            verify(eventPublisher).publish(eventCaptor.capture());
            final RaidCancelledEvent published = eventCaptor.getValue();
            assertThat(published.raidId()).isEqualTo(raidId);
            assertThat(published.participantUserIds())
                    .containsExactlyInAnyOrder(participantA, participantB);
        }

        @Test
        @DisplayName("activate — hostQrUrl 이 프론트엔드 딥링크 절대 URL 형식으로 발급된다")
        void activate_generatesHostQrUrlWithFrontendDeepLinkFormat() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final OffsetDateTime scheduledAt = OffsetDateTime.now().minusMinutes(10);
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED, creatorId, scheduledAt);
            when(raidRepository.findByIdForUpdate(raidId)).thenReturn(Optional.of(raid));
            when(systemClock.instant()).thenReturn(java.time.Instant.now());
            when(systemClock.getZone()).thenReturn(java.time.ZoneOffset.UTC);
            when(hostQrTokenGenerator.generateRawToken()).thenReturn("raw-token-abc");
            when(hostQrTokenGenerator.hashToken("raw-token-abc")).thenReturn("hash-abc");

            // when
            final HostQrSessionResponse response = raidService.activate(raidId, creatorId);

            // then
            assertThat(response.hostQrUrl())
                    .startsWith(TEST_FRONTEND_BASE_URL + "/r/" + raidId + "/verify?token=");
            assertThat(response.hostQrUrl())
                    .endsWith("raw-token-abc");
        }

        @Test
        @DisplayName("reissueHostQr — hostQrUrl 이 프론트엔드 딥링크 절대 URL 형식으로 재발급된다")
        void reissueHostQr_generatesHostQrUrlWithFrontendDeepLinkFormat() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.ACTIVE, creatorId,
                    OffsetDateTime.now().minusHours(1));
            when(raidRepository.findByIdForUpdate(raidId)).thenReturn(Optional.of(raid));
            when(systemClock.instant()).thenReturn(java.time.Instant.now());
            when(systemClock.getZone()).thenReturn(java.time.ZoneOffset.UTC);
            when(hostQrTokenGenerator.generateRawToken()).thenReturn("raw-token-xyz");
            when(hostQrTokenGenerator.hashToken("raw-token-xyz")).thenReturn("hash-xyz");

            // when
            final HostQrSessionResponse response = raidService.reissueHostQr(raidId, creatorId);

            // then
            assertThat(response.hostQrUrl())
                    .startsWith(TEST_FRONTEND_BASE_URL + "/r/" + raidId + "/verify?token=");
            assertThat(response.hostQrUrl())
                    .endsWith("raw-token-xyz");
        }

        @Test
        @DisplayName("findCompletedById — 유형 불일치 시 RAID_NOT_FOUND 예외를 던진다")
        void findCompletedById_typeMismatch_throwsNotFound() {
            // given
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.OFFICIAL, RaidStatus.COMPLETED);
            when(raidRepository.findById(raidId)).thenReturn(Optional.of(raid));

            // when & then
            assertThatThrownBy(() -> raidService.findCompletedById(raidId, RaidType.CITIZEN))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.RAID_NOT_FOUND));
        }
        @Test
        @DisplayName("completeRaid — ACTIVE 레이드를 완료하고 APPLIED+VERIFIED 참여자 목록을 RaidCompletedEvent 에 담아 Outbox 에 저장한다")
        void completeRaid_active_completesAndPublishesEventWithParticipants() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final UUID participantA = UUID.randomUUID();
            final UUID participantB = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.ACTIVE, creatorId,
                    OffsetDateTime.now().minusHours(1));
            when(raidRepository.findByIdForUpdate(raidId)).thenReturn(Optional.of(raid));
            when(systemClock.instant()).thenReturn(java.time.Instant.now());
            when(systemClock.getZone()).thenReturn(java.time.ZoneOffset.UTC);

            final EngagementParticipation participation1 = mock(EngagementParticipation.class);
            final EngagementParticipation participation2 = mock(EngagementParticipation.class);
            when(participation1.getUserId()).thenReturn(participantA);
            when(participation2.getUserId()).thenReturn(participantB);
            when(participationRepository.findByRaidIdAndStatusIn(
                    eq(raidId),
                    eq(List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED))))
                    .thenReturn(List.of(participation1, participation2));

            // when
            raidService.completeRaid(raidId, creatorId);

            // then
            assertThat(raid.getStatus()).isEqualTo(RaidStatus.COMPLETED);
            final ArgumentCaptor<RaidCompletedEvent> eventCaptor =
                    ArgumentCaptor.forClass(RaidCompletedEvent.class);
            verify(eventPublisher).publish(eventCaptor.capture());
            final RaidCompletedEvent published = eventCaptor.getValue();
            assertThat(published.raidId()).isEqualTo(raidId);
            assertThat(published.raidType()).isEqualTo(RaidType.CITIZEN);
            assertThat(published.participantUserIds())
                    .containsExactlyInAnyOrder(participantA, participantB);

            // Spring event 채널 — same-service 내부 정산 trigger 용으로 함께 발행되어야 한다
            final ArgumentCaptor<RaidCompletedEvent> springCaptor =
                    ArgumentCaptor.forClass(RaidCompletedEvent.class);
            verify(applicationEventPublisher).publishEvent(springCaptor.capture());
            assertThat(springCaptor.getValue().raidId()).isEqualTo(raidId);
        }
    }

    // ─── Negative Tests ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 예외 상황")
    class NegativeTests {

        @Test
        @DisplayName("findById — 존재하지 않는 레이드 ID 면 BusinessException(RAID_NOT_FOUND) 을 던진다")
        void findById_notFound_throwsBusinessException() {
            // given
            final UUID raidId = UUID.randomUUID();
            when(raidRepository.findById(raidId)).thenReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> raidService.findById(raidId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.RAID_NOT_FOUND));
        }

        @Test
        @DisplayName("createCitizenRaid — endAt 이 scheduledAt 이전이면 BusinessException(INVALID_RAID_STATE) 을 던진다")
        void createCitizenRaid_invalidScheduleWindow_throwsException() {
            // given
            final OffsetDateTime scheduledAt = OffsetDateTime.now().plusHours(4);
            final OffsetDateTime endAt = scheduledAt.minusHours(1);

            // when & then
            assertThatThrownBy(() -> raidService.createCitizenRaid(
                    UUID.randomUUID(), "제목", null, null, null, null, null, scheduledAt, endAt,
                    ActorState.REGISTERED))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.INVALID_RAID_STATE));
        }

        @Test
        @DisplayName("updateCitizenRaid — 소유자가 아닌 사용자가 수정하면 BusinessException(FORBIDDEN) 을 던진다")
        void updateCitizenRaid_notOwner_throwsForbidden() {
            // given
            final UUID raidId = UUID.randomUUID();
            final UUID creatorId = UUID.randomUUID();
            final UUID otherId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED, creatorId,
                    OffsetDateTime.now().plusHours(5));
            when(raidRepository.findById(raidId)).thenReturn(Optional.of(raid));

            // when & then
            assertThatThrownBy(() -> raidService.updateCitizenRaid(
                    raidId, otherId, null, null, null, null, null, null, null, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.FORBIDDEN));
        }

        @Test
        @DisplayName("cancelRaid — 취소 마감 경과 후 취소하면 BusinessException(CANCELLATION_DEADLINE_PASSED) 을 던진다")
        void cancelRaid_afterDeadline_throwsException() {
            // given
            final UUID creatorId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            // scheduledAt = 2시간 후 — canCancelAt(3h 이내) 실패, isDelayedAt(scheduled 상태, 예정시각 경과) 실패
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED, creatorId,
                    OffsetDateTime.now().plusHours(2));
            when(raidRepository.findById(raidId)).thenReturn(Optional.of(raid));
            when(systemClock.instant()).thenReturn(java.time.Instant.now());
            when(systemClock.getZone()).thenReturn(java.time.ZoneOffset.UTC);

            // when & then
            assertThatThrownBy(() -> raidService.cancelRaid(raidId, creatorId))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                            .isEqualTo(EngagementErrorCode.CANCELLATION_DEADLINE_PASSED));
        }
    }

    private static Raid buildRaid(final UUID id, final RaidType type, final RaidStatus status) {
        return buildRaid(id, type, status, UUID.randomUUID(), OffsetDateTime.now().plusHours(4));
    }

    private static Raid buildRaid(
            final UUID id,
            final RaidType type,
            final RaidStatus status,
            final UUID creatorId,
            final OffsetDateTime scheduledAt) {
        final Raid raid = Raid.builder()
                .id(id)
                .raidType(type)
                .creatorId(creatorId)
                .status(status)
                .title("테스트 레이드")
                .capacity(30)
                .scheduledAt(scheduledAt)
                .endAt(scheduledAt.plusHours(2))
                .build();
        return raid;
    }
}
