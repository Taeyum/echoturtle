package kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence;

import kr.echoturtle.monolithicapp.robotcollection.domain.HeatmapTile;
import kr.echoturtle.monolithicapp.robotcollection.domain.HeatmapTileId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 히트맵 타일 JPA Repository.
 *
 * @since 2026-04-23
 */
public interface HeatmapRepository extends JpaRepository<HeatmapTile, HeatmapTileId> {

    /**
     * 레이드 ID에 해당하는 모든 히트맵 타일을 조회한다.
     *
     * @param raidId 레이드 ID
     * @return 히트맵 타일 목록. 해당하는 타일이 없으면 빈 리스트. never {@code null}
     * @since 2026-04-23
     */
    @Query("SELECT h FROM HeatmapTile h WHERE h.id.raidId = :raidId")
    List<HeatmapTile> findByIdRaidId(@Param("raidId") UUID raidId);

    /**
     * 레이드 ID와 날짜에 해당하는 히트맵 타일을 조회한다.
     *
     * @param raidId  레이드 ID
     * @param tileDay 집계 날짜 (KST 기준)
     * @return 히트맵 타일 목록. 해당하는 타일이 없으면 빈 리스트. never {@code null}
     * @since 2026-04-23
     */
    @Query("SELECT h FROM HeatmapTile h WHERE h.id.raidId = :raidId AND h.id.tileDay = :tileDay")
    List<HeatmapTile> findByIdRaidIdAndIdTileDay(
            @Param("raidId") UUID raidId,
            @Param("tileDay") LocalDate tileDay);

    /**
     * 레이드 ID, 날짜, 쓰레기 유형에 해당하는 히트맵 타일을 조회한다.
     *
     * @param raidId    레이드 ID
     * @param tileDay   집계 날짜 (KST 기준)
     * @param trashType 쓰레기 유형 문자열 ({@link kr.echoturtle.monolithicapp.robotcollection.domain.TrashType} 열거값)
     * @return 히트맵 타일 목록. 해당하는 타일이 없으면 빈 리스트. never {@code null}
     * @since 2026-04-23
     */
    @Query("""
            SELECT h FROM HeatmapTile h
            WHERE h.id.raidId = :raidId
              AND h.id.tileDay = :tileDay
              AND h.id.trashType = :trashType
            """)
    List<HeatmapTile> findByIdRaidIdAndIdTileDayAndIdTrashType(
            @Param("raidId") UUID raidId,
            @Param("tileDay") LocalDate tileDay,
            @Param("trashType") String trashType);
}
