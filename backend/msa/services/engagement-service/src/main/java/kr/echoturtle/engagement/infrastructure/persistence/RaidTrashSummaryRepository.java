package kr.echoturtle.engagement.infrastructure.persistence;

import kr.echoturtle.engagement.domain.RaidTrashSummary;
import kr.echoturtle.engagement.domain.RaidTrashSummaryId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * 레이드 별 쓰레기 종류 집계 JPA Repository.
 *
 * <p>{@link #upsertIncrement} 는 PostgreSQL {@code ON CONFLICT DO UPDATE} 를 이용하여
 * 원자적 UPSERT + 증분을 수행한다. JPA dirty checking 대신 native query 를 직접 사용하여
 * 동시성 안전한 카운트 증분을 보장한다.</p>
 *
 * @since 2026-05-13
 */
public interface RaidTrashSummaryRepository extends JpaRepository<RaidTrashSummary, RaidTrashSummaryId> {

    /**
     * 레이드 ID 로 쓰레기 종류 집계 목록을 쓰레기 유형 오름차순으로 조회한다.
     *
     * @param raidId 레이드 ID
     * @return 해당 레이드의 종류별 집계 목록
     * @since 2026-05-13
     */
    List<RaidTrashSummary> findByRaidIdOrderByTrashTypeAsc(UUID raidId);

    /**
     * 지정 (raidId, trashType) 쌍의 count 를 수거 수량만큼 증분한다.
     *
     * <p>행이 없으면 INSERT, 이미 있으면 count + delta UPDATE 를 원자적으로 수행한다.
     * PostgreSQL {@code ON CONFLICT} 절로 동시성 안전한 UPSERT 를 보장한다.</p>
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 종류 문자열 (TrashType enum 의 name())
     * @param delta     증분할 수거 개수
     * @since 2026-05-13
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO engagement.raid_trash_summary (raid_id, trash_type, count, updated_at)
            VALUES (:raidId, :trashType, :delta, now())
            ON CONFLICT (raid_id, trash_type)
            DO UPDATE SET
                count      = engagement.raid_trash_summary.count + EXCLUDED.count,
                updated_at = now()
            """)
    void upsertIncrement(
            @Param("raidId") UUID raidId,
            @Param("trashType") String trashType,
            @Param("delta") int delta
    );
}
