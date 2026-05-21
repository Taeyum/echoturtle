package kr.echoturtle.engagement.application.scheduler;

import kr.echoturtle.engagement.application.CumulativeRankingService;
import kr.echoturtle.engagement.infrastructure.persistence.CumulativeRankingSnapshotRepository;
import kr.echoturtle.engagement.infrastructure.persistence.TurtleStatsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 누적 랭킹 스냅샷 스케줄러 — 매 분 0초 (테스트 편의 단축) 마다 누적 순위 스냅샷을 재산정하고,
 * 부팅 직후 / 10분 주기 catch-up 으로 missed 상황을 회복한다.
 *
 * <p><b>스냅샷 산출 source</b>: turtle_stats DESC top 100. turtle_stats 가 비어있으면
 * 산출 생략 (조건부 catch-up 이 동일 가드를 적용해 불필요한 refresh 를 차단한다).</p>
 *
 * <p><b>Catch-up 조건</b> (ApplicationReadyEvent + periodic 양쪽 동일):
 * <ol>
 *   <li>오늘(KST) snapshot row count = 0</li>
 *   <li>turtle_stats row count &gt; 0</li>
 * </ol>
 * 두 조건 모두 만족할 때만 {@link CumulativeRankingService#refreshDailyCumulativeSnapshot} 호출.</p>
 *
 * <p><b>ShedLock</b>: 누적 stats 재산정은 멱등하지만 multi-pod 환경에서 동시 refresh 가 발생하면
 * delete + saveAll 사이의 시간 window 가 늘어나 사용자가 일시적 빈 응답을 받을 수 있다.
 * {@link SchedulerLock} 으로 단일 파드만 refresh 하도록 격리한다.</p>
 *
 * @since 2026-05-18
 */
@Component
@RequiredArgsConstructor
@Slf4j
class RankingSnapshotScheduler {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final CumulativeRankingService rankingService;
    private final CumulativeRankingSnapshotRepository snapshotRepository;
    private final TurtleStatsRepository turtleStatsRepository;

    /**
     * 당일 누적 랭킹 스냅샷을 재산정한다.
     *
     * <p>실행 시각: 매 분 0초 (cron {@code "0 * * * * *"}, 테스트 편의 단축).</p>
     *
     * @since 2026-05-18
     */
    @SchedulerLock(
            name = "engagement.ranking-snapshot-daily",
            lockAtMostFor = "PT5M",
            lockAtLeastFor = "PT30S"
    )
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void runDailyCumulativeSnapshot() {
        final LocalDate today = LocalDate.now(KST);
        log.info("누적 랭킹 스냅샷 시작 — snapshotDate={}", today);
        try {
            this.rankingService.refreshDailyCumulativeSnapshot(today);
            log.info("누적 랭킹 스냅샷 완료");
        } catch (final Exception e) {
            log.error("누적 랭킹 스냅샷 실패 — snapshotDate={}", today, e);
        }
    }

    /**
     * 부팅 직후 오늘 snapshot 누락 여부를 확인하여 즉시 회복한다.
     *
     * <p>service down 으로 자정 cron 을 놓친 경우 부팅 시점에 사용자 화면을 정상화한다.
     * {@link #catchUpTodaySnapshotIfNeeded} 를 위임 호출하여 동일 조건을 적용한다.</p>
     *
     * @since 2026-05-20
     */
    @EventListener(ApplicationReadyEvent.class)
    public void runCatchUpOnStartup() {
        log.info("부팅 직후 누적 랭킹 스냅샷 catch-up 확인 시작");
        try {
            this.catchUpTodaySnapshotIfNeeded();
        } catch (final Exception e) {
            log.error("부팅 직후 catch-up 실패", e);
        }
    }

    /**
     * 10분 주기 catch-up 으로 missed 상황을 회복한다.
     *
     * <p>"오늘 snapshot 없음 + turtle_stats 존재" 조건을 만족할 때만 refresh.
     * 평시에는 조건 미충족으로 즉시 return 되어 부하가 거의 없다.</p>
     *
     * @since 2026-05-20
     */
    @SchedulerLock(
            name = "engagement.ranking-snapshot-catch-up",
            lockAtMostFor = "PT2M",
            lockAtLeastFor = "PT30S"
    )
    @Scheduled(cron = "0 */10 * * * *", zone = "Asia/Seoul")
    public void runCatchUpPeriodic() {
        try {
            this.catchUpTodaySnapshotIfNeeded();
        } catch (final Exception e) {
            log.error("periodic catch-up 실패", e);
        }
    }

    private void catchUpTodaySnapshotIfNeeded() {
        final LocalDate today = LocalDate.now(KST);
        final long todaySnapshotCount = this.snapshotRepository.countBySnapshotDate(today);
        if (todaySnapshotCount > 0) {
            return;
        }
        final long turtleStatsCount = this.turtleStatsRepository.count();
        if (turtleStatsCount == 0) {
            return;
        }
        log.info("누적 랭킹 catch-up 실행 — snapshotDate={}, turtleStatsCount={}", today, turtleStatsCount);
        this.rankingService.refreshDailyCumulativeSnapshot(today);
    }
}
