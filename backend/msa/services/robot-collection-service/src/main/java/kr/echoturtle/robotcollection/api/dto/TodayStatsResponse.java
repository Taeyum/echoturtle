package kr.echoturtle.robotcollection.api.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * 오늘의 수거 통계 응답 DTO.
 *
 * <p>KST 자정 기준으로 집계된 당일 수거 데이터를 반환한다.
 * {@code date} 메타데이터와 통계 본문({@code todayStats})을 분리하여 구성한다.</p>
 *
 * @param date       집계 기준 날짜 (KST)
 * @param todayStats 당일 수거 통계 상세
 * @since 2026-05-16
 */
public record TodayStatsResponse(
        LocalDate date,
        TodayStats todayStats
) {

    /**
     * 당일 수거 통계 상세 DTO.
     *
     * @param totalCollected   오늘 총 수거 개수
     * @param activeRobots     오늘 활동한 고유 로봇 수
     * @param activeRaids      현재 진행 중인 레이드 수 (robot-collection-service 책임 범위 외; 항상 0)
     * @param topTrashType     가장 많이 수거된 쓰레기 유형 (없으면 null)
     * @param collectionByType 쓰레기 유형별 상세 집계 목록
     * @since 2026-05-16
     */
    public record TodayStats(
            long totalCollected,
            int activeRobots,
            int activeRaids,
            String topTrashType,
            List<TrashTypeCount> collectionByType
    ) {
    }

    /**
     * 쓰레기 유형별 수거 횟수 및 비율 DTO.
     *
     * @param type    쓰레기 유형 문자열
     * @param count   수거 횟수
     * @param percent 전체 대비 비율 (소수점 1자리)
     * @since 2026-05-16
     */
    public record TrashTypeCount(
            String type,
            long count,
            BigDecimal percent
    ) {

        /**
         * 수거 횟수와 전체 합계로 비율을 계산하여 {@link TrashTypeCount}를 생성한다.
         *
         * <p>전체가 0이면 percent를 0.0으로 설정한다.</p>
         *
         * @param type  쓰레기 유형
         * @param count 수거 횟수
         * @param total 전체 수거 횟수
         * @return 비율이 계산된 DTO
         * @since 2026-05-16
         */
        public static TrashTypeCount of(final String type, final long count, final long total) {
            final BigDecimal percent;
            if (total == 0) {
                percent = BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
            } else {
                percent = BigDecimal.valueOf(count)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
            }
            return new TrashTypeCount(type, count, percent);
        }
    }
}
