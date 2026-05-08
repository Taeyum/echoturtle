package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 쓰레기 검출 JPA Spring Data Repository.
 *
 * @since 2026-05
 */
public interface TrashDetectionJpaRepository extends JpaRepository<TrashDetectionJpaEntity, UUID> {

    /**
     * 특정 raid 의 9 종 class 별 detection 카운트를 집계하여 내림차순으로 반환한다.
     *
     * <p>{@code detection_status='LOST'} 는 제외하고, {@code raid_id IS NULL} 인 raid 미연결 detection 도
     * WHERE 조건에 의해 자동 제외된다 ({@code raid_id = :raidId} 매칭).
     *
     * @param raidId 레이드 ID
     * @return {@code Object[]{class_id(Number), class_name(String), count(Number)}} count 내림차순
     * @since 2026-05-08
     */
    @Query(value = """
            SELECT td.class_id, td.class_name, COUNT(*) AS cnt
            FROM trash_detection td
            WHERE td.raid_id = :raidId
              AND td.detection_status <> 'LOST'
            GROUP BY td.class_id, td.class_name
            ORDER BY cnt DESC
            """, nativeQuery = true)
    List<Object[]> aggregateByRaidClassId(@Param("raidId") UUID raidId);
}
