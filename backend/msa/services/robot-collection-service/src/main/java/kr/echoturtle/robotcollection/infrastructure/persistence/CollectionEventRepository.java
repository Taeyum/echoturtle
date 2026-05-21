package kr.echoturtle.robotcollection.infrastructure.persistence;

import kr.echoturtle.robotcollection.domain.CollectionEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 수거 이벤트 JPA Repository.
 *
 * <p>조회 전용 메서드는 서비스 클래스 레벨 {@code @Transactional(readOnly = true)} 에 의해 자동으로 읽기 전용 트랜잭션으로 실행된다.</p>
 *
 * @since 2026-05-12
 */
public interface CollectionEventRepository extends JpaRepository<CollectionEvent, UUID> {

    /**
     * 수거 시각 범위 내 총 수거 개수 합계를 반환한다.
     *
     * @param start 시작 시각 (inclusive)
     * @param end   종료 시각 (exclusive)
     * @return 총 수거 개수. 이벤트가 없으면 0. never {@code null}
     * @since 2026-05-12
     */
    @Query(value = """
            SELECT COALESCE(SUM(e.count), 0)
            FROM robot_collection.collection_events e
            WHERE e.collected_at >= :start
              AND e.collected_at < :end
            """, nativeQuery = true)
    long sumCountByCollectedAtBetween(
            @Param("start") OffsetDateTime start,
            @Param("end") OffsetDateTime end);

    /**
     * 수거 시각 범위 내 활동한 고유 로봇 수를 반환한다.
     *
     * @param start 시작 시각 (inclusive)
     * @param end   종료 시각 (exclusive)
     * @return 활동 로봇 수. 0 이상의 정수
     * @since 2026-05-12
     */
    @Query(value = """
            SELECT COUNT(DISTINCT e.robot_id)
            FROM robot_collection.collection_events e
            WHERE e.collected_at >= :start
              AND e.collected_at < :end
            """, nativeQuery = true)
    int countDistinctRobotsBetween(
            @Param("start") OffsetDateTime start,
            @Param("end") OffsetDateTime end);

    /**
     * 수거 시각 범위 내 쓰레기 유형별 수거 횟수를 집계하여 내림차순으로 반환한다.
     *
     * @param start 시작 시각 (inclusive)
     * @param end   종료 시각 (exclusive)
     * @return {@code Object[]{trash_type(String), count(Number)}} count 내림차순. 이벤트가 없으면 빈 리스트. never {@code null}
     * @since 2026-05-12
     */
    @Query(value = """
            SELECT e.trash_type, SUM(e.count) AS cnt
            FROM robot_collection.collection_events e
            WHERE e.collected_at >= :start
              AND e.collected_at < :end
            GROUP BY e.trash_type
            ORDER BY cnt DESC
            """, nativeQuery = true)
    List<Object[]> aggregateByTrashTypeBetween(
            @Param("start") OffsetDateTime start,
            @Param("end") OffsetDateTime end);

    /**
     * 특정 레이드의 총 수거 개수 합계를 반환한다.
     *
     * @param raidId 레이드 ID
     * @return 총 수거 개수. 이벤트가 없으면 0. never {@code null}
     * @since 2026-05-12
     */
    @Query(value = """
            SELECT COALESCE(SUM(e.count), 0)
            FROM robot_collection.collection_events e
            WHERE e.raid_id = :raidId
            """, nativeQuery = true)
    long sumCountByRaidId(@Param("raidId") UUID raidId);

    /**
     * 특정 레이드의 쓰레기 유형별 수거 횟수를 집계하여 내림차순으로 반환한다.
     *
     * @param raidId 레이드 ID
     * @return {@code Object[]{trash_type(String), count(Number)}} count 내림차순. 이벤트가 없으면 빈 리스트. never {@code null}
     * @since 2026-05-12
     */
    @Query(value = """
            SELECT e.trash_type, SUM(e.count) AS cnt
            FROM robot_collection.collection_events e
            WHERE e.raid_id = :raidId
            GROUP BY e.trash_type
            ORDER BY cnt DESC
            """, nativeQuery = true)
    List<Object[]> aggregateByRaidTrashType(@Param("raidId") UUID raidId);
}
