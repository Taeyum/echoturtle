package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import kr.echoturtle.monolithicapp.engagement.domain.Turtle;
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
 * 거북이 JPA Repository.
 *
 * <p>PK가 {@code user_id}이므로 {@code findById(userId)}로 조회한다.</p>
 * <p>동시성: {@code @Version} Optimistic Lock 을 이중 보호로 유지하되,
 * 경험치 적립 경쟁 시나리오는 {@link #findByIdForUpdate}의 Pessimistic Lock 으로 선행 차단한다.</p>
 *
 * @since 2026-04-23
 */
public interface TurtleRepository extends JpaRepository<Turtle, UUID> {

    /**
     * 경험치 적립을 위해 비관락(FOR UPDATE)으로 Turtle을 조회한다.
     *
     * <p>lock timeout 은 5초로 제한한다. 락 대기 초과 시 예외가 발생하여 호출 트랜잭션이 롤백된다.</p>
     *
     * @param userId 사용자 ID (PK)
     * @return Turtle Optional
     * @since 2026-05-08
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT t FROM Turtle t WHERE t.userId = :userId")
    Optional<Turtle> findByIdForUpdate(@Param("userId") UUID userId);

    /**
     * 누적 포인트 내림차순으로 Turtle을 제한 조회한다.
     *
     * @param pageable 제한 조건
     * @return 포인트 내림차순 Turtle 목록
     * @since 2026-04-25
     */
    List<Turtle> findByOrderByTotalPointsDesc(Pageable pageable);
}
