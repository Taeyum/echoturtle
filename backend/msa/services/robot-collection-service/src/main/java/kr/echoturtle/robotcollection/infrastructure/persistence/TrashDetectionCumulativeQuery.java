package kr.echoturtle.robotcollection.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * trash_detection + raid_view 조인 기반 누적 집계 native query bean.
 *
 * <p>{@code robot_collection.trash_detection} 과 {@code robot_collection.raid_view} 를
 * native JOIN 하여 OFFICIAL 레이드에 연결된 LOST 제외 쓰레기 검출 누적 건수를 반환한다.</p>
 *
 * <p>쿼리는 ADR-975 §1.2 native query 정책에 따라 JPQL 이 아닌 native SQL 로 작성한다.
 * raid_type / detection_status 열거 값은 DB 컬럼 리터럴과 일치해야 한다.</p>
 *
 * @since 2026-05-17
 */
@Repository
@RequiredArgsConstructor
public class TrashDetectionCumulativeQuery {

    private static final String COUNT_OFFICIAL_COLLECTED_SQL = """
            SELECT COUNT(*)
            FROM robot_collection.trash_detection td
            JOIN robot_collection.raid_view rv ON rv.id = td.raid_id
            WHERE rv.raid_type = 'OFFICIAL'
              AND td.detection_status <> 'LOST'
            """;

    private final EntityManager entityManager;

    /**
     * OFFICIAL 레이드에 연결된 LOST 제외 쓰레기 검출 누적 건수를 반환한다.
     *
     * <p>raid_id 가 null 인 trash_detection 행은 JOIN 조건으로 자동 제외된다.
     * 결과 집합이 없는 경우 COUNT(*) 는 항상 0 을 반환하므로 null 이 반환되지 않는다.</p>
     *
     * @return OFFICIAL 레이드 연결 쓰레기 검출 누적 건수 (LOST 제외, 0 이상)
     * @since 2026-05-17
     */
    public long countOfficialCollected() {
        final Number result = (Number) this.entityManager
                .createNativeQuery(COUNT_OFFICIAL_COLLECTED_SQL)
                .getSingleResult();
        return result.longValue();
    }
}
