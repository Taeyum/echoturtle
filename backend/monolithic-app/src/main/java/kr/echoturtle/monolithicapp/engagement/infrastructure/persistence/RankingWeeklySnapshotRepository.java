package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import kr.echoturtle.monolithicapp.engagement.domain.RankingWeeklySnapshot;
import kr.echoturtle.monolithicapp.engagement.domain.RankingWeeklySnapshotId;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * 주간 랭킹 스냅샷 JPA Repository.
 *
 * @since 2026-04-23
 */
public interface RankingWeeklySnapshotRepository
        extends JpaRepository<RankingWeeklySnapshot, RankingWeeklySnapshotId> {

    /**
     * 특정 주간 시작일의 랭킹을 포인트 내림차순, 순위 오름차순으로 반환한다.
     *
     * @param weekStart 주간 시작일
     * @param pageable  페이지 설정 (상위 N명 조회 등)
     * @return 랭킹 스냅샷 목록
     * @since 2026-04-23
     */
    List<RankingWeeklySnapshot> findByWeekStartOrderByPointsDescRankAsc(LocalDate weekStart, Pageable pageable);

    /**
     * 특정 주간 시작일의 스냅샷을 전체 삭제하고 삭제 건수를 반환한다 (재산정 전 초기화용).
     *
     * @param weekStart 주간 시작일
     * @return 삭제된 스냅샷 건수
     * @since 2026-04-23
     */
    @Modifying
    @Query("delete from RankingWeeklySnapshot r where r.weekStart = :weekStart")
    int deleteByWeekStart(@Param("weekStart") LocalDate weekStart);
}
