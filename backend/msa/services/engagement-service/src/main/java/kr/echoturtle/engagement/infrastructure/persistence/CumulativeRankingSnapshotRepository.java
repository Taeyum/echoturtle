package kr.echoturtle.engagement.infrastructure.persistence;

import kr.echoturtle.engagement.domain.CumulativeRankingSnapshot;
import kr.echoturtle.engagement.domain.CumulativeRankingSnapshotId;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 누적 랭킹 스냅샷 JPA Repository.
 *
 * @since 2026-05-18
 */
public interface CumulativeRankingSnapshotRepository
        extends JpaRepository<CumulativeRankingSnapshot, CumulativeRankingSnapshotId> {

    /**
     * 특정 스냅샷 기준일의 랭킹을 포인트 내림차순, 순위 오름차순으로 반환한다.
     *
     * @param snapshotDate 스냅샷 기준일
     * @param pageable     페이지 설정 (상위 N명 조회 등)
     * @return 랭킹 스냅샷 목록
     * @since 2026-05-18
     */
    List<CumulativeRankingSnapshot> findBySnapshotDateOrderByPointsDescRankAsc(
            LocalDate snapshotDate, Pageable pageable);

    /**
     * 지정 날짜 이하에서 가장 최근 스냅샷을 조회한다.
     *
     * @param snapshotDate 조회 기준일
     * @return 가장 최근 스냅샷 1건
     * @since 2026-05-18
     */
    Optional<CumulativeRankingSnapshot> findFirstBySnapshotDateLessThanEqualOrderBySnapshotDateDesc(
            LocalDate snapshotDate);

    /**
     * 특정 스냅샷 기준일의 스냅샷을 전체 삭제하고 삭제 건수를 반환한다 (재산정 전 초기화용).
     *
     * @param snapshotDate 스냅샷 기준일
     * @return 삭제된 스냅샷 건수
     * @since 2026-05-18
     */
    @Modifying
    @Query("DELETE FROM CumulativeRankingSnapshot r WHERE r.snapshotDate = :snapshotDate")
    int deleteBySnapshotDate(@Param("snapshotDate") LocalDate snapshotDate);

    /**
     * 특정 스냅샷 기준일의 row 수를 반환한다 — catch-up 조건 평가용.
     *
     * @param snapshotDate 스냅샷 기준일
     * @return 해당 일자의 스냅샷 row 수
     * @since 2026-05-20
     */
    long countBySnapshotDate(LocalDate snapshotDate);
}
