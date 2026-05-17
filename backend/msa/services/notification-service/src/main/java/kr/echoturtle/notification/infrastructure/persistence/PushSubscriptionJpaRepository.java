package kr.echoturtle.notification.infrastructure.persistence;

import kr.echoturtle.notification.domain.PushSubscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Push 구독 JPA 조회 / 상태 전이 repository.
 *
 * <p>native upsert 는 {@link PushSubscriptionRepositoryImpl} 이 담당하며,
 * 본 인터페이스는 JPQL 기반의 단순 조회 / soft delete / 사용자 일괄 비활성화를 담당한다.</p>
 *
 * @since 2026-05-17
 */
public interface PushSubscriptionJpaRepository extends JpaRepository<PushSubscription, UUID> {

    /**
     * endpoint 로 활성 구독을 조회한다.
     *
     * @param endpoint 조회할 endpoint URL
     * @return 활성 구독; 미존재 또는 비활성 시 empty
     * @since 2026-05-17
     */
    @Query("SELECT p FROM PushSubscription p WHERE p.endpoint = :endpoint AND p.disabledAt IS NULL")
    Optional<PushSubscription> findActiveByEndpoint(@Param("endpoint") String endpoint);

    /**
     * 사용자의 활성 구독 목록을 조회한다.
     *
     * @param userId 사용자 ID
     * @return 활성 구독 목록; 없으면 빈 리스트
     * @since 2026-05-17
     */
    @Query("SELECT p FROM PushSubscription p WHERE p.userId = :userId AND p.disabledAt IS NULL")
    List<PushSubscription> findActiveByUserId(@Param("userId") UUID userId);

    /**
     * 사용자의 모든 활성 구독을 일괄 소프트 삭제한다.
     *
     * <p>이미 비활성화된 구독은 변경하지 않는다. 두 번 호출해도 두 번째는 0 row 를 반환한다 (멱등).</p>
     *
     * @param userId 소유 사용자 ID
     * @param now    비활성화 기준 시각
     * @return 변경된 row 수
     * @since 2026-05-17
     */
    @Modifying
    @Query("""
            UPDATE PushSubscription ps
               SET ps.disabledAt = :now,
                   ps.updatedAt  = :now
             WHERE ps.userId = :userId
               AND ps.disabledAt IS NULL
            """)
    int disableAllActiveByUserId(
            @Param("userId") UUID userId,
            @Param("now") OffsetDateTime now);
}
