package kr.echoturtle.home.infrastructure.engagement;

import java.util.Optional;

/**
 * engagement-service 활성 공식 레이드 단건 조회 클라이언트 포트.
 *
 * <p>home-service 는 이 포트를 통해 engagement-service
 * {@code GET /api/v1/raids/active?type=OFFICIAL} 을 동기 호출한다.</p>
 *
 * <p>장애(timeout/5xx/서킷 오픈) 시 구현체는 {@link Optional#empty()} 를 반환하며,
 * 호출자는 active raid 없음으로 처리한다.</p>
 *
 * @since 2026-05-18
 */
public interface ActiveRaidClient {

    /**
     * OFFICIAL 유형의 활성 레이드 단건을 조회한다.
     *
     * <p>활성 레이드가 없으면 {@link Optional#empty()},
     * 장애 시 fallback 으로 {@link Optional#empty()} 를 반환한다.</p>
     *
     * @return 활성 공식 레이드 응답 Optional (없거나 장애 시 empty)
     * @since 2026-05-18
     */
    Optional<ActiveRaidResponse> findActiveOfficialRaid();
}
