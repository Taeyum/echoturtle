package kr.echoturtle.engagement.application.scheduler;

import kr.echoturtle.engagement.application.CumulativeRankingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 누적 랭킹 스냅샷 스케줄러 — 매일 KST 00:00에 누적 순위 스냅샷을 재산정한다.
 *
 * <p>실행일(KST)을 스냅샷 기준일로 사용하여
 * {@link CumulativeRankingService#refreshDailyCumulativeSnapshot}에 위임한다.
 * 실패 시 예외를 삼키고 로그로 기록하여 다음 실행에 영향을 주지 않는다.</p>
 *
 * @since 2026-05-18
 */
@Component
@RequiredArgsConstructor
@Slf4j
class RankingSnapshotScheduler {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final CumulativeRankingService rankingService;

    /**
     * 당일 00시 기준 누적 랭킹 스냅샷을 재산정한다.
     *
     * <p>실행 시각: 매일 KST 00:00 (cron {@code "0 0 0 * * *"}).</p>
     *
     * @since 2026-05-18
     */
    @Scheduled(cron = "0 0 0 * * *", zone = "Asia/Seoul")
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
}
