package kr.echoturtle.engagement.application.scheduler;

import kr.echoturtle.engagement.application.CumulativeRankingService;
import kr.echoturtle.engagement.infrastructure.persistence.CumulativeRankingSnapshotRepository;
import kr.echoturtle.engagement.infrastructure.persistence.TurtleStatsRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link RankingSnapshotScheduler} 단위 테스트.
 *
 * <p>catch-up 조건 분기 (snapshot 존재 / turtle_stats 부재 / 두 조건 만족) 와
 * ApplicationReadyEvent / periodic catch-up 의 동일 동작을 검증한다.</p>
 *
 * @since 2026-05-20
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RankingSnapshotScheduler")
class RankingSnapshotSchedulerTest {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    @Mock
    CumulativeRankingService rankingService;

    @Mock
    CumulativeRankingSnapshotRepository snapshotRepository;

    @Mock
    TurtleStatsRepository turtleStatsRepository;

    @InjectMocks
    RankingSnapshotScheduler scheduler;

    @Nested
    @DisplayName("runDailyCumulativeSnapshot — 매일 KST 00:00")
    class DailyRun {

        @Test
        @DisplayName("Happy: refreshDailyCumulativeSnapshot 을 오늘 KST 날짜로 호출한다")
        void daily_callsRefreshWithToday() {
            scheduler.runDailyCumulativeSnapshot();

            verify(rankingService).refreshDailyCumulativeSnapshot(LocalDate.now(KST));
        }

        @Test
        @DisplayName("Edge: refreshDailyCumulativeSnapshot 이 예외를 던져도 catch 하여 스케줄러를 유지한다")
        void daily_exceptionSwallowed() {
            org.mockito.Mockito.doThrow(new RuntimeException("simulated"))
                    .when(rankingService).refreshDailyCumulativeSnapshot(any(LocalDate.class));

            // 예외가 밖으로 propagate 되지 않아야 한다
            scheduler.runDailyCumulativeSnapshot();
        }
    }

    @Nested
    @DisplayName("Catch-up 조건 분기")
    class CatchUpCondition {

        @Test
        @DisplayName("Happy: 오늘 snapshot=0 + turtle_stats>0 → refresh 호출")
        void bothConditionsMet_callsRefresh() {
            given(snapshotRepository.countBySnapshotDate(LocalDate.now(KST))).willReturn(0L);
            given(turtleStatsRepository.count()).willReturn(3L);

            scheduler.runCatchUpPeriodic();

            verify(rankingService).refreshDailyCumulativeSnapshot(LocalDate.now(KST));
        }

        @Test
        @DisplayName("Edge: 오늘 snapshot 이미 존재 → refresh 호출 안 함")
        void snapshotAlreadyExists_skipsRefresh() {
            given(snapshotRepository.countBySnapshotDate(LocalDate.now(KST))).willReturn(5L);

            scheduler.runCatchUpPeriodic();

            verify(rankingService, never()).refreshDailyCumulativeSnapshot(any(LocalDate.class));
            verify(turtleStatsRepository, never()).count();
        }

        @Test
        @DisplayName("Edge: turtle_stats 0 rows → refresh 호출 안 함")
        void turtleStatsEmpty_skipsRefresh() {
            given(snapshotRepository.countBySnapshotDate(LocalDate.now(KST))).willReturn(0L);
            given(turtleStatsRepository.count()).willReturn(0L);

            scheduler.runCatchUpPeriodic();

            verify(rankingService, never()).refreshDailyCumulativeSnapshot(any(LocalDate.class));
        }

        @Test
        @DisplayName("Edge: periodic refresh 가 예외를 던져도 catch 하여 다음 주기에 영향 없음")
        void periodicException_swallowed() {
            given(snapshotRepository.countBySnapshotDate(LocalDate.now(KST))).willReturn(0L);
            given(turtleStatsRepository.count()).willReturn(1L);
            org.mockito.Mockito.doThrow(new RuntimeException("simulated"))
                    .when(rankingService).refreshDailyCumulativeSnapshot(any(LocalDate.class));

            // 예외가 밖으로 propagate 되지 않아야 한다
            scheduler.runCatchUpPeriodic();
        }
    }

    @Nested
    @DisplayName("ApplicationReadyEvent — 부팅 직후 catch-up")
    class StartupCatchUp {

        @Test
        @DisplayName("Happy: 조건 만족 시 부팅 직후 refresh 를 trigger 한다")
        void startup_conditionMet_callsRefresh() {
            given(snapshotRepository.countBySnapshotDate(LocalDate.now(KST))).willReturn(0L);
            given(turtleStatsRepository.count()).willReturn(2L);

            scheduler.runCatchUpOnStartup();

            verify(rankingService).refreshDailyCumulativeSnapshot(LocalDate.now(KST));
        }

        @Test
        @DisplayName("Edge: 부팅 직후 예외 발생해도 시작 흐름은 유지된다")
        void startup_exceptionSwallowed() {
            given(snapshotRepository.countBySnapshotDate(LocalDate.now(KST))).willReturn(0L);
            given(turtleStatsRepository.count()).willReturn(1L);
            org.mockito.Mockito.doThrow(new RuntimeException("simulated"))
                    .when(rankingService).refreshDailyCumulativeSnapshot(any(LocalDate.class));

            scheduler.runCatchUpOnStartup();
        }
    }
}
