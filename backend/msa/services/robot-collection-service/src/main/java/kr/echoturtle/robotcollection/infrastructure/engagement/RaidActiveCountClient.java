package kr.echoturtle.robotcollection.infrastructure.engagement;

/**
 * engagement-service 활성 레이드 수 조회 클라이언트 포트.
 *
 * <p>robot-collection-service 는 이 포트를 통해 engagement-service
 * {@code GET /api/v1/raids/active-count?type={type}} 를 동기 호출한다.</p>
 *
 * <p>장애(timeout/5xx/서킷 오픈) 시 구현체는 {@code 0}을 반환하며,
 * 호출자는 별도 예외 처리 없이 기본값으로 대체 가능하다.</p>
 *
 * @since 2026-05-16
 */
public interface RaidActiveCountClient {

    /**
     * 지정 유형의 활성 레이드 수를 engagement-service에 조회한다.
     *
     * @param raidType 레이드 유형 (예: OFFICIAL)
     * @return 활성 레이드 수 (장애 시 0)
     */
    int countActive(String raidType);
}
