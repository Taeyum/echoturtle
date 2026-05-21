package kr.echoturtle.engagement.application;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import kr.echoturtle.engagement.application.event.RaidCancelledEvent;
import kr.echoturtle.engagement.application.event.RaidCompletedEvent;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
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
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RaidAutoCompletionService 단위 테스트.
 *
 * <p>SCHEDULED 만료 레이드 자동 취소 시나리오를 Given-When-Then 구조로 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RaidAutoCompletionService 단위 테스트")
class RaidAutoCompletionServiceTest {

    @Mock
    RaidRepository raidRepository;

    @Mock
    EngagementParticipationRepository participationRepository;

    @Mock
    EngagementEventPublisher eventPublisher;

    @Mock
    ApplicationEventPublisher applicationEventPublisher;

    @Mock
    MeterRegistry meterRegistry;

    @Mock
    Counter counter;

    @Mock
    Clock systemClock;

    @InjectMocks
    RaidAutoCompletionService service;

    private static final UUID RAID_ID = UUID.randomUUID();
    private static final OffsetDateTime EXPIRED_END_AT =
            OffsetDateTime.of(2026, 5, 10, 10, 0, 0, 0, ZoneOffset.UTC);
    private static final Instant NOW_INSTANT = Instant.parse("2026-05-10T11:00:00Z");

    @BeforeEach
    void setUpClock() {
        // lenient: Clock 을 사용하지 않는 early-return 테스트에서 UnnecessaryStubbingException 방지
        lenient().when(systemClock.instant()).thenReturn(NOW_INSTANT);
        lenient().when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: SCHEDULED + 만료 → 취소 성공")
    class HappyPath {

        @Test
        @DisplayName("SCHEDULED 만료 레이드 → cancel 호출 + Outbox 이벤트 발행 + meter increment + true 반환")
        void cancelExpiredScheduledRaid_scheduled_expired_returnsTrue() {
            // Given
            final Raid raid = buildScheduledRaid(EXPIRED_END_AT);
            final UUID participantId = UUID.randomUUID();
            final EngagementParticipation participation = buildParticipation(participantId);

            when(raidRepository.findByIdForScheduledUpdate(RAID_ID)).thenReturn(Optional.of(raid));
            when(participationRepository.findByRaidIdAndStatusIn(
                    RAID_ID,
                    List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED)
            )).thenReturn(List.of(participation));
            when(meterRegistry.counter(anyString())).thenReturn(counter);

            // When
            final boolean result = service.cancelExpiredScheduledRaid(RAID_ID);

            // Then
            assertThat(result).isTrue();
            assertThat(raid.getStatus()).isEqualTo(RaidStatus.CANCELLED);
            assertThat(raid.getCancelledAt()).isEqualTo(EXPIRED_END_AT);

            final ArgumentCaptor<RaidCancelledEvent> captor = ArgumentCaptor.forClass(RaidCancelledEvent.class);
            verify(eventPublisher).publish(captor.capture());
            final RaidCancelledEvent event = captor.getValue();
            assertThat(event.raidId()).isEqualTo(RAID_ID);
            assertThat(event.cancelledAt()).isEqualTo(EXPIRED_END_AT);
            assertThat(event.participantUserIds()).containsExactly(participantId);

            verify(counter).increment();
        }

        @Test
        @DisplayName("참여자가 없어도 Outbox 이벤트는 발행됨 (participantUserIds = 빈 리스트)")
        void cancelExpiredScheduledRaid_noParticipants_stillPublishesEvent() {
            // Given
            final Raid raid = buildScheduledRaid(EXPIRED_END_AT);

            when(raidRepository.findByIdForScheduledUpdate(RAID_ID)).thenReturn(Optional.of(raid));
            when(participationRepository.findByRaidIdAndStatusIn(any(), anyList()))
                    .thenReturn(List.of());
            when(meterRegistry.counter(anyString())).thenReturn(counter);

            // When
            final boolean result = service.cancelExpiredScheduledRaid(RAID_ID);

            // Then
            assertThat(result).isTrue();

            final ArgumentCaptor<RaidCancelledEvent> captor = ArgumentCaptor.forClass(RaidCancelledEvent.class);
            verify(eventPublisher).publish(captor.capture());
            assertThat(captor.getValue().participantUserIds()).isEmpty();
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("SCHEDULED + 미만료 (endAt > now) → no-op, false 반환")
        void cancelExpiredScheduledRaid_notExpired_returnsFalse() {
            // Given — now = 2026-05-10T11:00Z, endAt = 12:00Z (미만료)
            final OffsetDateTime futureEndAt = OffsetDateTime.ofInstant(NOW_INSTANT, ZoneOffset.UTC).plusHours(1);
            final Raid raid = buildScheduledRaid(futureEndAt);

            when(raidRepository.findByIdForScheduledUpdate(RAID_ID)).thenReturn(Optional.of(raid));

            // When
            final boolean result = service.cancelExpiredScheduledRaid(RAID_ID);

            // Then
            assertThat(result).isFalse();
            assertThat(raid.getStatus()).isEqualTo(RaidStatus.SCHEDULED);
            verify(eventPublisher, never()).publish(any(RaidCancelledEvent.class));
        }

        @Test
        @DisplayName("endAt 이 null 인 경우 → no-op, false 반환")
        void cancelExpiredScheduledRaid_nullEndAt_returnsFalse() {
            // Given
            final Raid raid = buildScheduledRaid(null);

            when(raidRepository.findByIdForScheduledUpdate(RAID_ID)).thenReturn(Optional.of(raid));

            // When
            final boolean result = service.cancelExpiredScheduledRaid(RAID_ID);

            // Then
            assertThat(result).isFalse();
            verify(eventPublisher, never()).publish(any(RaidCancelledEvent.class));
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("null raidId → false 반환 (조기 반환)")
        void cancelExpiredScheduledRaid_nullId_returnsFalse() {
            // When
            final boolean result = service.cancelExpiredScheduledRaid(null);

            // Then
            assertThat(result).isFalse();
            verify(raidRepository, never()).findByIdForScheduledUpdate(any());
        }

        @Test
        @DisplayName("레이드 미존재 (findByIdForScheduledUpdate → empty) → false 반환")
        void cancelExpiredScheduledRaid_raidNotFound_returnsFalse() {
            // Given
            when(raidRepository.findByIdForScheduledUpdate(RAID_ID)).thenReturn(Optional.empty());

            // When
            final boolean result = service.cancelExpiredScheduledRaid(RAID_ID);

            // Then
            assertThat(result).isFalse();
            verify(eventPublisher, never()).publish(any(RaidCancelledEvent.class));
        }

        @Test
        @DisplayName("ACTIVE 상태 레이드 → status mismatch, no-op, false 반환")
        void cancelExpiredScheduledRaid_activeStatus_returnsFalse() {
            // Given
            final Raid raid = buildRaidWithStatus(RaidStatus.ACTIVE, EXPIRED_END_AT);
            when(raidRepository.findByIdForScheduledUpdate(RAID_ID)).thenReturn(Optional.of(raid));

            // When
            final boolean result = service.cancelExpiredScheduledRaid(RAID_ID);

            // Then
            assertThat(result).isFalse();
            verify(eventPublisher, never()).publish(any(RaidCancelledEvent.class));
        }

        @Test
        @DisplayName("이미 CANCELLED 상태 레이드 → status mismatch, no-op, false 반환")
        void cancelExpiredScheduledRaid_alreadyCancelled_returnsFalse() {
            // Given — CANCELLED 는 직접 builder 로 만들 수 없으므로 SCHEDULED → cancel 호출 후 상태 재조회 모방
            final Raid raid = buildScheduledRaid(EXPIRED_END_AT);
            raid.cancel(EXPIRED_END_AT); // CANCELLED 상태로 전이
            // 이미 CANCELLED 상태인 Raid 를 findByIdForScheduledUpdate 가 반환하는 시나리오
            final Raid cancelledRaid = buildRaidWithStatus(RaidStatus.CANCELLED, EXPIRED_END_AT);
            when(raidRepository.findByIdForScheduledUpdate(RAID_ID)).thenReturn(Optional.of(cancelledRaid));

            // When
            final boolean result = service.cancelExpiredScheduledRaid(RAID_ID);

            // Then
            assertThat(result).isFalse();
            verify(eventPublisher, never()).publish(any(RaidCancelledEvent.class));
        }
    }

    // ─── ACTIVE → COMPLETED 자동 완료 ──────────────────────────────────────────

    @Nested
    @DisplayName("completeExpiredActiveRaid — ACTIVE → COMPLETED 자동 전이")
    class ActiveCompletion {

        @Test
        @DisplayName("ACTIVE 만료 → raid.complete + Outbox + Spring event 동반 발행 + meter increment + true 반환")
        void activeExpired_completesAndEmitsBothChannels() {
            // Given
            final Raid raid = buildRaidWithStatus(RaidStatus.ACTIVE, EXPIRED_END_AT);
            final UUID participantId = UUID.randomUUID();

            when(raidRepository.findByIdForActiveUpdate(RAID_ID)).thenReturn(Optional.of(raid));
            when(participationRepository.findByRaidIdAndStatusIn(
                    RAID_ID,
                    List.of(ParticipationStatus.APPLIED, ParticipationStatus.VERIFIED)
            )).thenReturn(List.of(buildParticipation(participantId)));
            when(meterRegistry.counter(anyString())).thenReturn(counter);

            // When
            final boolean result = service.completeExpiredActiveRaid(RAID_ID);

            // Then
            assertThat(result).isTrue();
            assertThat(raid.getStatus()).isEqualTo(RaidStatus.COMPLETED);

            final ArgumentCaptor<RaidCompletedEvent> outboxCaptor = ArgumentCaptor.forClass(RaidCompletedEvent.class);
            verify(eventPublisher).publish(outboxCaptor.capture());
            assertThat(outboxCaptor.getValue().raidId()).isEqualTo(RAID_ID);
            assertThat(outboxCaptor.getValue().participantUserIds()).containsExactly(participantId);

            final ArgumentCaptor<RaidCompletedEvent> springCaptor = ArgumentCaptor.forClass(RaidCompletedEvent.class);
            verify(applicationEventPublisher).publishEvent(springCaptor.capture());
            assertThat(springCaptor.getValue().raidId()).isEqualTo(RAID_ID);

            verify(counter).increment();
        }

        @Test
        @DisplayName("SCHEDULED 상태 (ACTIVE 아님) → no-op, false 반환, 어떤 이벤트도 발행 안 됨")
        void notActive_returnsFalse() {
            final Raid raid = buildScheduledRaid(EXPIRED_END_AT);
            when(raidRepository.findByIdForActiveUpdate(RAID_ID)).thenReturn(Optional.of(raid));

            final boolean result = service.completeExpiredActiveRaid(RAID_ID);

            assertThat(result).isFalse();
            assertThat(raid.getStatus()).isEqualTo(RaidStatus.SCHEDULED);
            verify(eventPublisher, never()).publish(any(RaidCompletedEvent.class));
            verify(applicationEventPublisher, never()).publishEvent(any(RaidCompletedEvent.class));
        }

        @Test
        @DisplayName("ACTIVE + 미만료 (endAt > now) → no-op, false 반환")
        void notExpired_returnsFalse() {
            final OffsetDateTime futureEndAt = OffsetDateTime.ofInstant(NOW_INSTANT, ZoneOffset.UTC).plusHours(1);
            final Raid raid = buildRaidWithStatus(RaidStatus.ACTIVE, futureEndAt);
            when(raidRepository.findByIdForActiveUpdate(RAID_ID)).thenReturn(Optional.of(raid));

            final boolean result = service.completeExpiredActiveRaid(RAID_ID);

            assertThat(result).isFalse();
            verify(eventPublisher, never()).publish(any(RaidCompletedEvent.class));
            verify(applicationEventPublisher, never()).publishEvent(any(RaidCompletedEvent.class));
        }

        @Test
        @DisplayName("null raidId → 조기 반환 false, repository 미호출")
        void nullId_returnsFalse() {
            final boolean result = service.completeExpiredActiveRaid(null);

            assertThat(result).isFalse();
            verify(raidRepository, never()).findByIdForActiveUpdate(any());
        }

        @Test
        @DisplayName("raid not found → false 반환")
        void notFound_returnsFalse() {
            when(raidRepository.findByIdForActiveUpdate(RAID_ID)).thenReturn(Optional.empty());

            final boolean result = service.completeExpiredActiveRaid(RAID_ID);

            assertThat(result).isFalse();
            verify(eventPublisher, never()).publish(any(RaidCompletedEvent.class));
            verify(applicationEventPublisher, never()).publishEvent(any(RaidCompletedEvent.class));
        }
    }

    // ─── Test Fixtures ─────────────────────────────────────────────────────────

    private static Raid buildScheduledRaid(final OffsetDateTime endAt) {
        return Raid.builder()
                .id(RAID_ID)
                .raidType(RaidType.OFFICIAL)
                .status(RaidStatus.SCHEDULED)
                .title("테스트 레이드")
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().minusHours(3))
                .endAt(endAt)
                .build();
    }

    private static Raid buildRaidWithStatus(final RaidStatus status, final OffsetDateTime endAt) {
        final Raid raid = Raid.builder()
                .id(RAID_ID)
                .raidType(RaidType.OFFICIAL)
                .status(RaidStatus.SCHEDULED)
                .title("테스트 레이드")
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().minusHours(3))
                .endAt(endAt)
                .build();
        if (status == RaidStatus.ACTIVE) {
            raid.activate(OffsetDateTime.now().minusHours(2));
        } else if (status == RaidStatus.CANCELLED) {
            raid.cancel(endAt != null ? endAt : OffsetDateTime.now());
        }
        return raid;
    }

    private static EngagementParticipation buildParticipation(final UUID userId) {
        return EngagementParticipation.builder()
                .id(UUID.randomUUID())
                .raidId(RAID_ID)
                .userId(userId)
                .actorStateAtCreation(kr.echoturtle.engagement.domain.ActorState.REGISTERED)
                .build();
    }
}
