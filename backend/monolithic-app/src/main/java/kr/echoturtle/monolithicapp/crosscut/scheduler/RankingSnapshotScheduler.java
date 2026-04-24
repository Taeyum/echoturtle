package kr.echoturtle.monolithicapp.crosscut.scheduler;

import kr.echoturtle.monolithicapp.engagement.application.RankingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 주간 랭킹 스냅샷 스케줄러 — 매주 월요일 KST 03:00에 직전 주 스냅샷을 재산정한다.
 *
 * <p>직전 주 월요일~일요일 범위를 계산하여 {@link RankingService#refreshWeeklySnapshot}에 위임한다.
 * 실패 시 예외를 삼키고 로그로 기록하여 다음 실행에 영향을 주지 않는다.</p>
 *
 * @since 2026-04-24
 */
@Component
@RequiredArgsConstructor
@Slf4j
class RankingSnapshotScheduler {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final RankingService rankingService;

    /**
     * 직전 주(월~일)의 랭킹 스냅샷을 재산정한다.
     *
     * <p>실행 시각: 매주 월요일 KST 03:00 (cron {@code "0 0 3 ? * MON"}).
     * 직전 주 월요일 = 오늘 - 7일의 MONDAY, 직전 주 일요일 = 직전 주 월요일 + 6일.</p>
     *
     * @since 2026-04-24
     */
    @Scheduled(cron = "0 0 3 ? * MON", zone = "Asia/Seoul")
    public void runWeeklySnapshot() {
        LocalDate today = LocalDate.now(KST);
        LocalDate lastMonday = today.minusWeeks(1).with(DayOfWeek.MONDAY);
        LocalDate lastSunday = lastMonday.plusDays(6);

        log.info("주간 랭킹 스냅샷 시작 — {} ~ {}", lastMonday, lastSunday);
        try {
            this.rankingService.refreshWeeklySnapshot(lastMonday, lastSunday);
            log.info("주간 랭킹 스냅샷 완료");
        } catch (Exception e) {
            log.error("주간 랭킹 스냅샷 실패 — weekStart={}", lastMonday, e);
        }
    }
}
