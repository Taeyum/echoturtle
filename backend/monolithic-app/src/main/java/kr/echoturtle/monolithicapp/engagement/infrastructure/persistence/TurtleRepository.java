package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * 거북이 JPA Repository.
 *
 * <p>PK가 {@code user_id}이므로 {@code findById(userId)}로 조회한다.</p>
 * <p>동시성: Optimistic Lock({@code @Version}) — 호출자(TurtleStatsListener)에서
 * {@code @Retryable(OptimisticLockingFailureException.class, maxAttempts = 3)} 처리.</p>
 *
 * @since 2026-04-23
 */
public interface TurtleRepository extends JpaRepository<Turtle, UUID> {

    /**
     * 누적 포인트 내림차순으로 Turtle을 제한 조회한다.
     *
     * @param pageable 제한 조건
     * @return 포인트 내림차순 Turtle 목록
     * @since 2026-04-25
     */
    List<Turtle> findByOrderByTotalPointsDesc(Pageable pageable);
}
