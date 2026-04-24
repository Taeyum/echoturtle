package kr.echoturtle.monolithicapp.robotcollection.infrastructure.persistence;

import kr.echoturtle.monolithicapp.robotcollection.domain.HeatmapTile;
import kr.echoturtle.monolithicapp.robotcollection.domain.HeatmapTileId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    /**
     * 히트맵 타일 수거 횟수를 원자적으로 증분(UPSERT)한다 — PostgreSQL ON CONFLICT 활용.
     *
     * <p>동시 다중 로봇 이벤트 수신 시 JPA save() 기반 read-modify-write의 lost update 문제를
     * 방지하기 위해 단일 SQL UPSERT로 교체하였다. 타일이 존재하면 count를 delta만큼 더하고,
     * 존재하지 않으면 delta 값으로 신규 삽입한다.</p>
     *
     * <p>호출 진입점은 cross-cutting 이벤트 리스너(Issue #26)에서 연결한다.
     * 이 메서드는 {@code @Transactional} 쓰기 트랜잭션 내에서 호출해야 한다.</p>
     *
     * @param tileId    타일 식별자 문자열 (예: "14/13754/6215")
     * @param tileDay   집계 기준 날짜 (KST)
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 유형 문자열
     * @param delta     증가량 (양수)
     * @param tileLat   타일 중심 위도
     * @param tileLng   타일 중심 경도
     * @param density   밀도 등급 문자열 (LOW/MEDIUM/HIGH)
     * @since 2026-04-23
     */
    @Modifying
    @Query(value = """
            INSERT INTO robot_collection_heatmap_tile
                (tile_id, tile_day, raid_id, trash_type, count, tile_lat, tile_lng, density, updated_at)
            VALUES
                (:tileId, :tileDay, :raidId, :trashType, :delta, :tileLat, :tileLng, :density, now())
            ON CONFLICT (tile_id, tile_day, raid_id, trash_type) DO UPDATE
                SET count      = robot_collection_heatmap_tile.count + EXCLUDED.count,
                    updated_at = now()
            """, nativeQuery = true)
    void upsertIncrementCount(
            @Param("tileId") String tileId,
            @Param("tileDay") LocalDate tileDay,
            @Param("raidId") UUID raidId,
            @Param("trashType") String trashType,
            @Param("delta") int delta,
            @Param("tileLat") double tileLat,
            @Param("tileLng") double tileLng,
            @Param("density") String density);
}
