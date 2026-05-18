package kr.echoturtle.robotcollection.infrastructure.persistence;

import kr.echoturtle.robotcollection.domain.HeatmapTile;
import kr.echoturtle.robotcollection.domain.HeatmapTileId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 히트맵 타일 JPA Repository.
 *
 * <p>조회 전용 메서드는 서비스 클래스 레벨 {@code @Transactional(readOnly = true)} 에 의해 자동으로 읽기 전용 트랜잭션으로 실행된다.</p>
 *
 * @since 2026-05-12
 */
public interface HeatmapTileRepository extends JpaRepository<HeatmapTile, HeatmapTileId> {

    /**
     * 특정 레이드와 날짜 범위 내의 히트맵 타일 목록을 조회한다.
     *
     * @param raidId   레이드 ID
     * @param fromDay  시작 날짜 (inclusive)
     * @param toDay    종료 날짜 (inclusive)
     * @return 해당 조건의 히트맵 타일 목록. 없으면 빈 리스트. never {@code null}
     * @since 2026-05-12
     */
    @Query("""
            SELECT t FROM HeatmapTile t
            WHERE t.id.raidId = :raidId
              AND t.id.tileDay BETWEEN :fromDay AND :toDay
            ORDER BY t.count DESC
            """)
    List<HeatmapTile> findByRaidIdAndTileDayBetween(
            @Param("raidId") UUID raidId,
            @Param("fromDay") LocalDate fromDay,
            @Param("toDay") LocalDate toDay);

    /**
     * 특정 날짜 범위 내의 모든 히트맵 타일 목록을 수거 횟수 내림차순으로 조회한다.
     *
     * @param fromDay 시작 날짜 (inclusive)
     * @param toDay   종료 날짜 (inclusive)
     * @return 해당 기간의 히트맵 타일 목록. 없으면 빈 리스트. never {@code null}
     * @since 2026-05-12
     */
    @Query("""
            SELECT t FROM HeatmapTile t
            WHERE t.id.tileDay BETWEEN :fromDay AND :toDay
            ORDER BY t.count DESC
            """)
    List<HeatmapTile> findByTileDayBetween(
            @Param("fromDay") LocalDate fromDay,
            @Param("toDay") LocalDate toDay);

    /**
     * 특정 레이드의 전체 기간 히트맵 타일 목록을 수거 횟수 내림차순으로 조회한다.
     *
     * <p>날짜 필터 없이 해당 레이드에 속한 모든 타일을 반환한다.
     * heatmap detail endpoint 에서 전체 기간 조회 시 사용한다.</p>
     *
     * @param raidId 레이드 ID
     * @return 해당 레이드의 히트맵 타일 목록. 없으면 빈 리스트. never {@code null}
     * @since 2026-05-18
     */
    @Query("""
            SELECT t FROM HeatmapTile t
            WHERE t.id.raidId = :raidId
            ORDER BY t.count DESC
            """)
    List<HeatmapTile> findAllByRaidId(@Param("raidId") UUID raidId);
}
