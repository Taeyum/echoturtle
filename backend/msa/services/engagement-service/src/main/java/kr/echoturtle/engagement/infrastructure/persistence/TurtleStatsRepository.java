package kr.echoturtle.engagement.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import kr.echoturtle.engagement.domain.TurtleStats;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 거북이 통계 JPA Repository.
 *
 * <p>PK 가 {@code user_id}이므로 {@code findById(userId)}로 조회한다.</p>
 * <p>동시성: {@code @Version} Optimistic Lock 을 이중 보호로 유지하되,
 * 경험치 적립 경쟁 시나리오는 {@link #findByIdForUpdate}의 Pessimistic Lock 으로 선행 차단한다.</p>
 *
 * @since 2026-05-11
 */
public interface TurtleStatsRepository extends JpaRepository<TurtleStats, UUID> {

    /**
     * 경험치 적립을 위해 비관락(FOR UPDATE)으로 거북이 통계를 조회한다.
     *
     * <p>lock timeout 은 5초로 제한한다. 락 대기 초과 시 예외가 발생하여 호출 트랜잭션이 롤백된다.</p>
     *
     * @param userId 사용자 ID (PK)
     * @return TurtleStats Optional
     * @since 2026-05-11
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT t FROM TurtleStats t WHERE t.userId = :userId")
    Optional<TurtleStats> findByIdForUpdate(@Param("userId") UUID userId);

    /**
     * 누적 포인트 내림차순으로 거북이 통계를 제한 조회한다.
     *
     * @param pageable 제한 조건
     * @return 포인트 내림차순 TurtleStats 목록
     * @since 2026-05-11
     */
    List<TurtleStats> findByOrderByTotalPointsDesc(Pageable pageable);
}
