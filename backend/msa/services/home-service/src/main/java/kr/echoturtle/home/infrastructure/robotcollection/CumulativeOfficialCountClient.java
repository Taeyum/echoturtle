package kr.echoturtle.home.infrastructure.robotcollection;

/**
 * robot-collection-service 누적 공식 수거 건수 조회 클라이언트 포트.
 *
 * <p>home-service 는 이 포트를 통해 robot-collection-service
 * {@code GET /api/v1/collections/cumulative/official-count} 를 동기 호출한다.</p>
 *
 * <p>장애(timeout/5xx/서킷 오픈) 시 구현체는 {@code 0}을 반환하며,
 * 호출자는 별도 예외 처리 없이 기본값으로 대체 가능하다.</p>
 *
 * @since 2026-05-17
 */
public interface CumulativeOfficialCountClient {

    /**
     * OFFICIAL 레이드에 연결된 쓰레기 수거 누적 건수를 robot-collection-service 에 조회한다.
     *
     * @return 누적 공식 수거 건수 (장애 시 0)
     */
    long count();
}
