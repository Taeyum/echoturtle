package kr.echoturtle.monolithicapp.iot.adapter.out.persistence.jpa;

import java.util.List;
import java.util.Optional;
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
     * SSE Last-Event-ID replay 대상 row 를 조회한다.
     *
     * <p>지정 레이드 내에서 {@code lastId} 보다 큰 id를 가지며 {@code excludedStatus} 가 아닌
     * 검출 row 를 id 오름차순으로 최대 100건 반환한다.
     * 호출 측은 {@code excludedStatus} 에 {@code "LOST"} 를 전달해야 한다.</p>
     *
     * @param raidId         레이드 ID
     * @param lastId         마지막으로 수신한 검출 ID (이 값보다 큰 id만 조회)
     * @param excludedStatus 제외할 detection_status 값 (호출 측에서 {@code "LOST"} 전달)
     * @return id 오름차순 최대 100건
     * @since 2026-05
     */
    List<TrashDetectionJpaEntity> findTop100ByRaidIdAndIdGreaterThanAndDetectionStatusNotOrderByIdAsc(
            UUID raidId,
            UUID lastId,
            String excludedStatus
    );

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

    @Query(value = """
            SELECT COUNT(*)
            FROM trash_detection td
            JOIN engagement_raid r ON r.id = td.raid_id
            WHERE r.raid_type = 'OFFICIAL'
              AND td.detection_status <> 'LOST'
            """, nativeQuery = true)
    long countOfficialCollectedDetections();

    List<TrashDetectionJpaEntity> findTop50ByRaidIdAndClassIdAndImageUrlIsNotNullAndDetectionStatusNotOrderByObservedAtDesc(
            UUID raidId,
            int classId,
            String excludedStatus
    );

    /**
     * SSE relay 대상 쓰레기 검출 row 를 조회한다.
     *
     * <p>{@code raid_id IS NULL} 은 진행 중인 레이드에 연결되지 않은 검출이므로 제외한다.
     * {@code LOST} 상태는 수거 대상 검출 이벤트가 아니므로 제외한다.</p>
     *
     * @param detectionId 쓰레기 검출 ID
     * @return relay 대상 row
     * @since 2026-05
     */
    @Query("""
            SELECT td
            FROM TrashDetectionJpaEntity td
            WHERE td.id = :detectionId
              AND td.raidId IS NOT NULL
              AND td.detectionStatus <> 'LOST'
            """)
    Optional<TrashDetectionJpaEntity> findStreamPayloadCandidateById(@Param("detectionId") UUID detectionId);
}
