package kr.echoturtle.robotcollection.application;

import kr.echoturtle.robotcollection.infrastructure.persistence.TrashDetectionCumulativeQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 누적 공식 수거 통계 조회 애플리케이션 서비스.
 *
 * <p>OFFICIAL 레이드에 연결된 trash_detection 중 LOST 상태를 제외한
 * 누적 건수({@link #countOfficialCollected()})를 제공한다.</p>
 *
 * <p>집계는 {@link TrashDetectionCumulativeQuery} 의 native JOIN 쿼리로 수행한다.
 * raid_id 가 null 인 trash_detection 행은 JOIN 조건에 의해 자동 제외된다.</p>
 *
 * @since 2026-05-17
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CumulativeStatsService {

    private final TrashDetectionCumulativeQuery cumulativeQuery;

    /**
     * OFFICIAL 레이드에 연결된 LOST 제외 쓰레기 검출 누적 건수를 반환한다.
     *
     * <p>데이터가 없으면 0 을 반환한다. 결과가 음수이거나 null 일 수 없다.</p>
     *
     * @return OFFICIAL 레이드 연결 쓰레기 검출 누적 건수 (LOST 제외, 0 이상)
     * @since 2026-05-17
     */
    public long countOfficialCollected() {
        return this.cumulativeQuery.countOfficialCollected();
    }
}
