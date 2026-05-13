package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import kr.echoturtle.monolithicapp.engagement.domain.RaidTrashSummary;
import kr.echoturtle.monolithicapp.engagement.domain.RaidTrashSummaryId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * 레이드별 쓰레기 유형 집계 JPA Repository.
 *
 * @since 2026-05-13
 */
public interface RaidTrashSummaryRepository extends JpaRepository<RaidTrashSummary, RaidTrashSummaryId> {

    /**
     * 레이드 ID에 해당하는 모든 쓰레기 집계 행을 쓰레기 유형 오름차순으로 조회한다.
     *
     * @param raidId 레이드 ID
     * @return 쓰레기 집계 목록. 해당 레이드의 수거 기록이 없으면 빈 리스트. never {@code null}
     * @since 2026-05-13
     */
    List<RaidTrashSummary> findByRaidIdOrderByTrashTypeAsc(UUID raidId);

    /**
     * 레이드-쓰레기 유형 조합의 집계 횟수를 수거 수량만큼 원자적으로 증분(UPSERT)한다.
     *
     * <p>행이 존재하면 {@code count + delta}, 존재하지 않으면 {@code count = delta}로 신규 삽입한다.
     * PostgreSQL {@code ON CONFLICT}를 사용하므로 동시 다중 이벤트 수신 시 lost update 없이 안전하게
     * 증분한다.</p>
     *
     * @param raidId    레이드 ID
     * @param trashType 쓰레기 유형 문자열 ({@link kr.echoturtle.monolithicapp.robotcollection.domain.TrashType} 열거값)
     * @param delta     증분할 수거 개수
     * @since 2026-05-13
     */
    @Modifying
    @Query(value = """
            INSERT INTO raid_trash_summary (raid_id, trash_type, count, updated_at)
            VALUES (:raidId, :trashType, :delta, now())
            ON CONFLICT (raid_id, trash_type) DO UPDATE
                SET count      = raid_trash_summary.count + EXCLUDED.count,
                    updated_at = now()
            """, nativeQuery = true)
    void upsertIncrement(
            @Param("raidId") UUID raidId,
            @Param("trashType") String trashType,
            @Param("delta") int delta
    );
}
