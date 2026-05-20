package kr.echoturtle.engagement.scheduler;

import kr.echoturtle.engagement.application.RaidAutoCompletionService;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.infrastructure.persistence.RaidRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atMost;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RaidAutoCompletionScheduler 단위 테스트.
 *
 * <p>run cap 도달, dedup, empty 즉시 종료 시나리오를 검증한다.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RaidAutoCompletionScheduler 단위 테스트")
class RaidAutoCompletionSchedulerTest {

    @Mock
    RaidRepository raidRepository;

    @Mock
    RaidAutoCompletionService raidAutoCompletionService;

    @Mock
    Clock systemClock;

    @InjectMocks
    RaidAutoCompletionScheduler scheduler;

    @BeforeEach
    void setUpClock() {
        lenient().when(systemClock.instant()).thenReturn(Instant.parse("2026-05-10T11:00:00Z"));
        lenient().when(systemClock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("빈 결과 즉시 종료 — no infinite loop")
        void cancelExpiredScheduledRaids_emptyResponse_returnsImmediately() {
            // Given
            when(raidRepository.findExpiredRaidIdsByStatus(
                    eq(RaidStatus.SCHEDULED), any(), any(PageRequest.class)))
                    .thenReturn(List.of());

            // When
            scheduler.cancelExpiredScheduledRaids();

            // Then — repository 를 한 번만 조회하고 서비스 호출 없음
            verify(raidRepository, times(1))
                    .findExpiredRaidIdsByStatus(any(), any(), any());
            verify(raidAutoCompletionService, never()).cancelExpiredScheduledRaid(any());
        }

        @Test
        @DisplayName("단일 레이드 처리 후 다음 조회에서 빈 결과 → 정상 종료")
        void cancelExpiredScheduledRaids_singleRaid_processedAndStops() {
            // Given
            final UUID raidId = UUID.randomUUID();
            when(raidRepository.findExpiredRaidIdsByStatus(
                    eq(RaidStatus.SCHEDULED), any(), any(PageRequest.class)))
                    .thenReturn(List.of(raidId))
                    .thenReturn(List.of());
            when(raidAutoCompletionService.cancelExpiredScheduledRaid(raidId)).thenReturn(true);

            // When
            scheduler.cancelExpiredScheduledRaids();

            // Then
            verify(raidAutoCompletionService, times(1)).cancelExpiredScheduledRaid(raidId);
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("run cap MAX_RAIDS_PER_RUN 도달 시 처리 중단")
        void cancelExpiredScheduledRaids_runCapReached_stopsProcessing() {
            // Given — 매번 새로운 고유 ID 100건 반환하여 run cap(500)에 도달하도록 설정
            when(raidRepository.findExpiredRaidIdsByStatus(
                    eq(RaidStatus.SCHEDULED), any(), any(PageRequest.class)))
                    .thenAnswer(inv -> {
                        final List<UUID> ids = new ArrayList<>();
                        for (int i = 0; i < 100; i++) {
                            ids.add(UUID.randomUUID());
                        }
                        return ids;
                    });
            when(raidAutoCompletionService.cancelExpiredScheduledRaid(any())).thenReturn(true);

            // When
            scheduler.cancelExpiredScheduledRaids();

            // Then — 최대 5번 chunk 조회(100 * 5 = 500 = MAX_RAIDS_PER_RUN)
            verify(raidRepository, atMost(6))
                    .findExpiredRaidIdsByStatus(any(), any(), any());
            // 서비스는 최대 500회 호출
            verify(raidAutoCompletionService, atMost(500)).cancelExpiredScheduledRaid(any());
        }

        @Test
        @DisplayName("attemptedRaidIds dedup — 같은 id 가 두 chunk 에 포함되어도 한 번만 처리")
        void cancelExpiredScheduledRaids_dedup_sameIdProcessedOnce() {
            // Given — 1차 조회에서 raidId 반환, 2차에서 같은 raidId 또 반환 (dedup 대상)
            final UUID raidId = UUID.randomUUID();
            when(raidRepository.findExpiredRaidIdsByStatus(
                    eq(RaidStatus.SCHEDULED), any(), any(PageRequest.class)))
                    .thenReturn(List.of(raidId))   // 1차 조회
                    .thenReturn(List.of(raidId))   // 2차 조회 — 같은 ID (filter 되어야 함)
                    .thenReturn(List.of());          // 3차 조회 — 빈 결과로 종료
            when(raidAutoCompletionService.cancelExpiredScheduledRaid(raidId)).thenReturn(true);

            // When
            scheduler.cancelExpiredScheduledRaids();

            // Then — 서비스는 dedup 으로 한 번만 호출됨
            verify(raidAutoCompletionService, times(1)).cancelExpiredScheduledRaid(raidId);
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("개별 레이드 처리 중 RuntimeException 발생 시 WARN 로그 + 다음 레이드 계속 처리")
        void cancelExpiredScheduledRaids_individualFailure_continuesProcessing() {
            // Given
            final UUID failRaidId = UUID.randomUUID();
            final UUID successRaidId = UUID.randomUUID();

            when(raidRepository.findExpiredRaidIdsByStatus(
                    eq(RaidStatus.SCHEDULED), any(), any(PageRequest.class)))
                    .thenReturn(List.of(failRaidId, successRaidId))
                    .thenReturn(List.of());
            when(raidAutoCompletionService.cancelExpiredScheduledRaid(failRaidId))
                    .thenThrow(new RuntimeException("DB error"));
            when(raidAutoCompletionService.cancelExpiredScheduledRaid(successRaidId))
                    .thenReturn(true);

            // When — RuntimeException 이 전파되지 않고 정상 종료되어야 함
            scheduler.cancelExpiredScheduledRaids();

            // Then — 실패 후에도 성공 레이드 처리됨
            verify(raidAutoCompletionService, times(1)).cancelExpiredScheduledRaid(failRaidId);
            verify(raidAutoCompletionService, times(1)).cancelExpiredScheduledRaid(successRaidId);
        }
    }

    // ─── ACTIVE Completion Path ────────────────────────────────────────────────

    @Nested
    @DisplayName("ACTIVE 자동 완료: completeExpiredActiveRaids 시나리오")
    class ActiveCompletion {

        @Test
        @DisplayName("Happy: 빈 결과 즉시 종료 — no infinite loop")
        void completeExpiredActiveRaids_emptyResponse_returnsImmediately() {
            // Given
            when(raidRepository.findExpiredRaidIdsByStatus(
                    eq(RaidStatus.ACTIVE), any(), any(PageRequest.class)))
                    .thenReturn(List.of());

            // When
            scheduler.completeExpiredActiveRaids();

            // Then
            verify(raidRepository, times(1))
                    .findExpiredRaidIdsByStatus(eq(RaidStatus.ACTIVE), any(), any());
            verify(raidAutoCompletionService, never()).completeExpiredActiveRaid(any());
        }

        @Test
        @DisplayName("Happy: 단일 레이드 처리 후 다음 조회에서 빈 결과 → 정상 종료")
        void completeExpiredActiveRaids_singleRaid_processedAndStops() {
            // Given
            final UUID raidId = UUID.randomUUID();
            when(raidRepository.findExpiredRaidIdsByStatus(
                    eq(RaidStatus.ACTIVE), any(), any(PageRequest.class)))
                    .thenReturn(List.of(raidId))
                    .thenReturn(List.of());
            when(raidAutoCompletionService.completeExpiredActiveRaid(raidId)).thenReturn(true);

            // When
            scheduler.completeExpiredActiveRaids();

            // Then
            verify(raidAutoCompletionService, times(1)).completeExpiredActiveRaid(raidId);
        }

        @Test
        @DisplayName("Edge: run cap MAX_RAIDS_PER_RUN 도달 시 처리 중단")
        void completeExpiredActiveRaids_runCapReached_stopsProcessing() {
            // Given — 매번 새로운 고유 ID 100건 반환하여 run cap(500)에 도달하도록 설정
            when(raidRepository.findExpiredRaidIdsByStatus(
                    eq(RaidStatus.ACTIVE), any(), any(PageRequest.class)))
                    .thenAnswer(inv -> {
                        final List<UUID> ids = new ArrayList<>();
                        for (int i = 0; i < 100; i++) {
                            ids.add(UUID.randomUUID());
                        }
                        return ids;
                    });
            when(raidAutoCompletionService.completeExpiredActiveRaid(any())).thenReturn(true);

            // When
            scheduler.completeExpiredActiveRaids();

            // Then — 최대 5번 chunk 조회(100 * 5 = 500 = MAX_RAIDS_PER_RUN)
            verify(raidRepository, atMost(6))
                    .findExpiredRaidIdsByStatus(eq(RaidStatus.ACTIVE), any(), any());
            verify(raidAutoCompletionService, atMost(500)).completeExpiredActiveRaid(any());
        }

        @Test
        @DisplayName("Edge: attemptedRaidIds dedup — 같은 id 가 두 chunk 에 포함되어도 한 번만 처리")
        void completeExpiredActiveRaids_dedup_sameIdProcessedOnce() {
            // Given
            final UUID raidId = UUID.randomUUID();
            when(raidRepository.findExpiredRaidIdsByStatus(
                    eq(RaidStatus.ACTIVE), any(), any(PageRequest.class)))
                    .thenReturn(List.of(raidId))
                    .thenReturn(List.of(raidId))
                    .thenReturn(List.of());
            when(raidAutoCompletionService.completeExpiredActiveRaid(raidId)).thenReturn(true);

            // When
            scheduler.completeExpiredActiveRaids();

            // Then — 서비스는 dedup 으로 한 번만 호출됨
            verify(raidAutoCompletionService, times(1)).completeExpiredActiveRaid(raidId);
        }

        @Test
        @DisplayName("Negative: 개별 레이드 처리 중 RuntimeException 발생 시 WARN 로그 + 다음 레이드 계속 처리")
        void completeExpiredActiveRaids_individualFailure_continuesProcessing() {
            // Given
            final UUID failRaidId = UUID.randomUUID();
            final UUID successRaidId = UUID.randomUUID();

            when(raidRepository.findExpiredRaidIdsByStatus(
                    eq(RaidStatus.ACTIVE), any(), any(PageRequest.class)))
                    .thenReturn(List.of(failRaidId, successRaidId))
                    .thenReturn(List.of());
            when(raidAutoCompletionService.completeExpiredActiveRaid(failRaidId))
                    .thenThrow(new RuntimeException("DB error"));
            when(raidAutoCompletionService.completeExpiredActiveRaid(successRaidId))
                    .thenReturn(true);

            // When — RuntimeException 이 전파되지 않고 정상 종료되어야 함
            scheduler.completeExpiredActiveRaids();

            // Then — 실패 후에도 성공 레이드 처리됨
            verify(raidAutoCompletionService, times(1)).completeExpiredActiveRaid(failRaidId);
            verify(raidAutoCompletionService, times(1)).completeExpiredActiveRaid(successRaidId);
        }
    }
}
