package kr.echoturtle.home.application;

import kr.echoturtle.home.infrastructure.robotcollection.CumulativeOfficialCountClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * home-service BFF composite 응답 빌더.
 *
 * <p>여러 downstream service 에서 데이터를 수집하여
 * {@code GET /api/v1/home/active} 응답을 조합한다.</p>
 *
 * <p>각 downstream 호출은 Resilience4j fallback 으로 보호되어
 * 개별 서비스 장애가 composite 응답 전체 실패로 전파되지 않는다.</p>
 *
 * @since 2026-05-17
 */
@Component
@RequiredArgsConstructor
public class HomeActiveResponseBuilder {

    private final CumulativeOfficialCountClient cumulativeOfficialCountClient;

    /**
     * OFFICIAL 레이드 누적 수거 건수를 조회한다.
     *
     * <p>robot-collection-service 장애 시 Resilience4j fallback 으로 {@code 0}을 반환하며,
     * composite 응답의 {@code cumulativeStats.officialCollectedCount} 필드를 채운다.</p>
     *
     * @return 누적 공식 수거 건수 (장애 시 0)
     */
    public long getOfficialCollectedCount() {
        return this.cumulativeOfficialCountClient.count();
    }
}
