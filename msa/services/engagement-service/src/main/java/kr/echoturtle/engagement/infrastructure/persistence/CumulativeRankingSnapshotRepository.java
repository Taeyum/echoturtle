package kr.echoturtle.engagement.infrastructure.persistence;

import kr.echoturtle.engagement.domain.CumulativeRankingSnapshot;
import kr.echoturtle.engagement.domain.CumulativeRankingSnapshotId;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 누적 랭킹 스냅샷 JPA Repository.
 *
 * <p>최신 스냅샷 시각 조회, 상위 N 명 조회, 특정 사용자의 랭킹 조회를 제공한다.</p>
 *
 * @since 2026-05-17
 */
public interface CumulativeRankingSnapshotRepository
        extends JpaRepository<CumulativeRankingSnapshot, CumulativeRankingSnapshotId> {

    /**
     * 특정 스냅샷 시각의 상위 N 명 랭킹을 조회한다.
     *
     * @param snapshotAt 스냅샷 시각
     * @param pageable   상위 N 개 제한 (rank ASC 정렬)
     * @return 랭킹 목록 (rank 오름차순)
     * @since 2026-05-17
     */
    List<CumulativeRankingSnapshot> findBySnapshotAtOrderByRankAsc(
            Instant snapshotAt, Pageable pageable);

    /**
     * 특정 스냅샷 시각의 특정 사용자 랭킹을 조회한다.
     *
     * @param snapshotAt 스냅샷 시각
     * @param userId     사용자 ID
     * @return 사용자 랭킹 Optional
     * @since 2026-05-17
     */
    Optional<CumulativeRankingSnapshot> findBySnapshotAtAndUserId(
            Instant snapshotAt, UUID userId);

    /**
     * 가장 최신 스냅샷 시각을 조회한다.
     *
     * <p>스냅샷이 존재하지 않으면 빈 Optional 을 반환한다.</p>
     *
     * @return 최신 스냅샷 시각 Optional
     * @since 2026-05-17
     */
    @Query("SELECT MAX(s.snapshotAt) FROM CumulativeRankingSnapshot s")
    Optional<Instant> findLatestSnapshotAt();

    /**
     * 특정 스냅샷 시각의 특정 사용자 랭킹 존재 여부를 확인한다.
     *
     * @param snapshotAt 스냅샷 시각
     * @param userId     사용자 ID
     * @return 존재 여부
     * @since 2026-05-17
     */
    @Query("""
            SELECT COUNT(s) > 0 FROM CumulativeRankingSnapshot s
            WHERE s.snapshotAt = :snapshotAt AND s.userId = :userId
            """)
    boolean existsBySnapshotAtAndUserId(
            @Param("snapshotAt") Instant snapshotAt,
            @Param("userId") UUID userId);
}
