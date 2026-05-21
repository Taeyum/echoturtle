package kr.echoturtle.home.infrastructure.robotcollection;

import java.time.LocalDate;

/**
 * robot-collection-service {@code GET /api/v1/collections/today-stats} 응답 DTO.
 *
 * <p>robot-collection-service 의 {@code TodayStatsResponse} contract 를 공유한다.
 * home-service 는 {@code todayStats.totalCollected} 필드만 사용한다.</p>
 *
 * @param date       집계 기준 날짜 (KST)
 * @param todayStats 당일 수거 통계 상세
 * @since 2026-05-18
 */
public record TodayStatsResponse(
        LocalDate date,
        TodayStats todayStats
) {

    /**
     * 당일 수거 통계 상세.
     *
     * @param totalCollected 오늘 총 수거 건수
     * @since 2026-05-18
     */
    public record TodayStats(long totalCollected) {
    }
}
