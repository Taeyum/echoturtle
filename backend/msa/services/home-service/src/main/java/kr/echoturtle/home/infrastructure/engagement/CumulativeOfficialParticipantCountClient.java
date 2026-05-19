package kr.echoturtle.home.infrastructure.engagement;

/**
 * engagement-service 공식 레이드 누적 참여자 수 조회 클라이언트 포트.
 *
 * <p>home-service 는 이 포트를 통해 engagement-service
 * {@code GET /api/v1/participations/cumulative/official-count} 를 동기 호출한다.</p>
 *
 * <p>장애(timeout/5xx/서킷 오픈) 시 구현체는 {@code 0}을 반환하며,
 * 호출자는 별도 예외 처리 없이 기본값으로 대체 가능하다.</p>
 *
 * @since 2026-05-19
 */
public interface CumulativeOfficialParticipantCountClient {

    /**
     * OFFICIAL 레이드에 참여한 누적 참여자 수를 engagement-service 에 조회한다.
     *
     * @return 공식 레이드 누적 참여자 수 (장애 시 0)
     * @since 2026-05-19
     */
    long count();
}
