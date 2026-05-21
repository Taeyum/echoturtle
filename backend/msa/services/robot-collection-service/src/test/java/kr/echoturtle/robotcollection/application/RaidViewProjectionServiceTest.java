package kr.echoturtle.robotcollection.application;

import kr.echoturtle.robotcollection.application.event.RaidActivatedEvent;
import kr.echoturtle.robotcollection.application.event.RaidCancelledEvent;
import kr.echoturtle.robotcollection.application.event.RaidCompletedEvent;
import kr.echoturtle.robotcollection.application.event.RaidCreatedEvent;
import kr.echoturtle.robotcollection.infrastructure.persistence.RaidViewEntity;
import kr.echoturtle.robotcollection.infrastructure.persistence.RaidViewRepository;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.LifecycleStatus;
import kr.echoturtle.robotcollection.infrastructure.persistence.enums.RaidType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RaidViewProjectionService} 단위 테스트.
 *
 * <p>핵심 회귀 시나리오:
 * <ul>
 *   <li>out-of-order 수신 시 monotonic rule (created 가 늦게 도착해도 status downgrade 금지)</li>
 *   <li>4 lifecycle 이벤트 (created/activated/completed/cancelled) 의 정상 projection</li>
 *   <li>row 부재 + raidType null 시 activated/completed/cancelled 의 skip 정책</li>
 * </ul>
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RaidViewProjectionService 단위 테스트")
class RaidViewProjectionServiceTest {

    private static final UUID RAID_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 5, 17, 12, 0, 0, 0, ZoneOffset.UTC);
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW.toInstant(), ZoneOffset.UTC);

    @Mock
    private RaidViewRepository raidViewRepository;

    private RaidViewProjectionService service;

    @BeforeEach
    void setUp() {
        this.service = new RaidViewProjectionService(this.raidViewRepository, FIXED_CLOCK);
    }

    // ─── Happy: 정상 projection ─────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 4 lifecycle projection")
    class HappyProjection {

        @Test
        @DisplayName("applyCreated — row 부재 시 SCHEDULED 상태로 신규 INSERT")
        void applyCreated_newRow_insertScheduled() {
            // given
            when(raidViewRepository.findById(RAID_ID)).thenReturn(Optional.empty());
            final RaidCreatedEvent event = new RaidCreatedEvent(
                    RAID_ID, "OFFICIAL", UUID.randomUUID(), NOW, NOW.plusHours(1), NOW);

            // when
            service.applyCreated(event);

            // then
            final ArgumentCaptor<RaidViewEntity> captor = ArgumentCaptor.forClass(RaidViewEntity.class);
            verify(raidViewRepository).save(captor.capture());
            assertThat(captor.getValue().getId()).isEqualTo(RAID_ID);
            assertThat(captor.getValue().getRaidType()).isEqualTo(RaidType.OFFICIAL);
            assertThat(captor.getValue().getLifecycleStatus()).isEqualTo(LifecycleStatus.SCHEDULED);
        }

        @Test
        @DisplayName("applyActivated — 기존 SCHEDULED row 가 있으면 ACTIVE 로 갱신")
        void applyActivated_existingRow_updateToActive() {
            // given
            final RaidViewEntity existing = RaidViewEntity.create(
                    RAID_ID, RaidType.OFFICIAL, LifecycleStatus.SCHEDULED, NOW.minusHours(1));
            when(raidViewRepository.findById(RAID_ID)).thenReturn(Optional.of(existing));
            final RaidActivatedEvent event = new RaidActivatedEvent(RAID_ID, "OFFICIAL", NOW);

            // when
            service.applyActivated(event);

            // then
            assertThat(existing.getLifecycleStatus()).isEqualTo(LifecycleStatus.ACTIVE);
            verify(raidViewRepository, never()).save(any());
        }

        @Test
        @DisplayName("applyCompleted — 기존 ACTIVE row 가 있으면 COMPLETED 로 갱신")
        void applyCompleted_existingRow_updateToCompleted() {
            // given
            final RaidViewEntity existing = RaidViewEntity.create(
                    RAID_ID, RaidType.OFFICIAL, LifecycleStatus.ACTIVE, NOW.minusMinutes(30));
            when(raidViewRepository.findById(RAID_ID)).thenReturn(Optional.of(existing));
            final RaidCompletedEvent event = new RaidCompletedEvent(RAID_ID, "OFFICIAL", NOW);

            // when
            service.applyCompleted(event);

            // then
            assertThat(existing.getLifecycleStatus()).isEqualTo(LifecycleStatus.COMPLETED);
        }

        @Test
        @DisplayName("applyCancelled — 기존 ACTIVE row 가 있으면 CANCELLED 로 갱신")
        void applyCancelled_existingRow_updateToCancelled() {
            // given
            final RaidViewEntity existing = RaidViewEntity.create(
                    RAID_ID, RaidType.OFFICIAL, LifecycleStatus.ACTIVE, NOW.minusMinutes(30));
            when(raidViewRepository.findById(RAID_ID)).thenReturn(Optional.of(existing));
            final RaidCancelledEvent event = new RaidCancelledEvent(RAID_ID, "OFFICIAL", NOW);

            // when
            service.applyCancelled(event);

            // then
            assertThat(existing.getLifecycleStatus()).isEqualTo(LifecycleStatus.CANCELLED);
        }
    }

    // ─── P0-2 회귀: out-of-order monotonic rule ─────────────────────────────────

    @Nested
    @DisplayName("P0-2 회귀: out-of-order monotonic rule")
    class OutOfOrderMonotonic {

        @Test
        @DisplayName("applyCreated — activated 가 먼저 도달하여 ACTIVE 상태인 row 에 created 가 늦게 도달해도 ACTIVE 유지")
        void applyCreated_existingActiveRow_keepsActive() {
            // given — activated 가 먼저 도달하여 ACTIVE 로 upsert 된 상태
            final RaidViewEntity existingActive = RaidViewEntity.create(
                    RAID_ID, RaidType.OFFICIAL, LifecycleStatus.ACTIVE, NOW.minusMinutes(5));
            when(raidViewRepository.findById(RAID_ID)).thenReturn(Optional.of(existingActive));
            final RaidCreatedEvent lateCreated = new RaidCreatedEvent(
                    RAID_ID, "OFFICIAL", UUID.randomUUID(), NOW.minusHours(1), NOW, NOW);

            // when
            service.applyCreated(lateCreated);

            // then — ACTIVE 유지, SCHEDULED 로 downgrade 금지
            assertThat(existingActive.getLifecycleStatus()).isEqualTo(LifecycleStatus.ACTIVE);
            verify(raidViewRepository, never()).save(any());
        }

        @Test
        @DisplayName("applyCreated — completed 가 먼저 도달하여 COMPLETED 상태인 row 에 created 가 늦게 도달해도 COMPLETED 유지")
        void applyCreated_existingCompletedRow_keepsCompleted() {
            // given
            final RaidViewEntity existingCompleted = RaidViewEntity.create(
                    RAID_ID, RaidType.OFFICIAL, LifecycleStatus.COMPLETED, NOW.minusMinutes(10));
            when(raidViewRepository.findById(RAID_ID)).thenReturn(Optional.of(existingCompleted));
            final RaidCreatedEvent lateCreated = new RaidCreatedEvent(
                    RAID_ID, "OFFICIAL", UUID.randomUUID(), NOW.minusHours(2), NOW.minusHours(1), NOW);

            // when
            service.applyCreated(lateCreated);

            // then
            assertThat(existingCompleted.getLifecycleStatus()).isEqualTo(LifecycleStatus.COMPLETED);
            verify(raidViewRepository, never()).save(any());
        }

        @Test
        @DisplayName("applyCreated — cancelled 가 먼저 도달하여 CANCELLED 상태인 row 에 created 가 늦게 도달해도 CANCELLED 유지")
        void applyCreated_existingCancelledRow_keepsCancelled() {
            // given
            final RaidViewEntity existingCancelled = RaidViewEntity.create(
                    RAID_ID, RaidType.OFFICIAL, LifecycleStatus.CANCELLED, NOW.minusMinutes(15));
            when(raidViewRepository.findById(RAID_ID)).thenReturn(Optional.of(existingCancelled));
            final RaidCreatedEvent lateCreated = new RaidCreatedEvent(
                    RAID_ID, "OFFICIAL", UUID.randomUUID(), NOW.minusHours(3), NOW.minusHours(2), NOW);

            // when
            service.applyCreated(lateCreated);

            // then
            assertThat(existingCancelled.getLifecycleStatus()).isEqualTo(LifecycleStatus.CANCELLED);
            verify(raidViewRepository, never()).save(any());
        }
    }

    // ─── Edge: out-of-order upsert (row 부재 + raidType null) ────────────────────

    @Nested
    @DisplayName("Edge: out-of-order upsert / skip 정책")
    class OutOfOrderUpsert {

        @Test
        @DisplayName("applyActivated — row 부재 + raidType 존재 시 ACTIVE 상태로 out-of-order upsert")
        void applyActivated_noRowWithRaidType_outOfOrderUpsert() {
            // given
            when(raidViewRepository.findById(RAID_ID)).thenReturn(Optional.empty());
            final RaidActivatedEvent event = new RaidActivatedEvent(RAID_ID, "OFFICIAL", NOW);

            // when
            service.applyActivated(event);

            // then
            final ArgumentCaptor<RaidViewEntity> captor = ArgumentCaptor.forClass(RaidViewEntity.class);
            verify(raidViewRepository).save(captor.capture());
            assertThat(captor.getValue().getLifecycleStatus()).isEqualTo(LifecycleStatus.ACTIVE);
            assertThat(captor.getValue().getRaidType()).isEqualTo(RaidType.OFFICIAL);
        }

        @Test
        @DisplayName("applyActivated — row 부재 + raidType null 이면 skip (구버전 payload 후방 호환)")
        void applyActivated_noRowAndRaidTypeNull_skip() {
            // given
            when(raidViewRepository.findById(RAID_ID)).thenReturn(Optional.empty());
            final RaidActivatedEvent event = new RaidActivatedEvent(RAID_ID, null, NOW);

            // when
            service.applyActivated(event);

            // then — save 호출 없음
            verify(raidViewRepository, never()).save(any());
        }

        @Test
        @DisplayName("applyCreated — 알 수 없는 raidType 이면 skip")
        void applyCreated_unknownRaidType_skip() {
            // given
            when(raidViewRepository.findById(RAID_ID)).thenReturn(Optional.empty());
            final RaidCreatedEvent event = new RaidCreatedEvent(
                    RAID_ID, "UNKNOWN", UUID.randomUUID(), NOW, NOW.plusHours(1), NOW);

            // when
            service.applyCreated(event);

            // then
            verify(raidViewRepository, never()).save(any());
        }
    }
}
