package kr.echoturtle.home.infrastructure.robotcollection;

/**
 * robot-collection-service 오늘 수거 통계 조회 클라이언트 포트.
 *
 * <p>home-service 는 이 포트를 통해 robot-collection-service
 * {@code GET /api/v1/collections/today-stats} 를 동기 호출한다.</p>
 *
 * <p>장애(timeout/5xx/서킷 오픈) 시 구현체는 {@code totalCollected=0} 인 기본값을 반환하며,
 * 호출자는 별도 예외 처리 없이 기본값으로 대체 가능하다.</p>
 *
 * @since 2026-05-18
 */
public interface TodayStatsClient {

    /**
     * KST 자정 기준 오늘의 총 수거 건수를 조회한다.
     *
     * @return 오늘 총 수거 건수 (장애 시 0)
     * @since 2026-05-18
     */
    long getTotalCollectedToday();
}
