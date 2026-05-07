package kr.echoturtle.monolithicapp.notification.infrastructure.persistence;

import kr.echoturtle.monolithicapp.notification.domain.PushSubscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 푸시 구독 JPA 조회 / 상태 전이 repository.
 *
 * <p>native upsert 는 {@link PushSubscriptionRepository} 와 {@link PushSubscriptionRepositoryImpl} 가 담당하며,
 * 본 인터페이스는 JPQL 기반의 단순 조회 / soft delete 처리 / failure 관리를 담당한다.</p>
 *
 * @since 2026-05-07
 */
public interface PushSubscriptionJpaRepository extends JpaRepository<PushSubscription, UUID> {

    /**
     * id 와 userId 가 모두 일치하는 구독을 조회한다.
     *
     * @param id     구독 ID
     * @param userId 소유 사용자 ID
     * @return 구독; 미존재 또는 소유자 불일치 시 empty
     * @since 2026-05-07
     */
    Optional<PushSubscription> findByIdAndUserId(UUID id, UUID userId);

    /**
     * 사용자의 활성 구독 목록을 조회한다.
     *
     * <p>{@code disabledAt IS NULL} 이고 {@code expiresAt} 이 존재하면 {@code now} 이후인 것만 반환한다.</p>
     *
     * @param userId 사용자 ID
     * @param now    만료 기준 시각
     * @return 활성 구독 목록
     * @since 2026-05-07
     */
    @Query("""
            SELECT p FROM PushSubscription p
             WHERE p.userId = :userId
               AND p.disabledAt IS NULL
               AND (p.expiresAt IS NULL OR p.expiresAt > :now)
            """)
    List<PushSubscription> findActiveByUserId(
            @Param("userId") UUID userId,
            @Param("now") OffsetDateTime now);

    /**
     * id 와 userId 가 일치하는 활성 구독을 소프트 삭제한다.
     *
     * <p>ownership 검증을 포함하여 다른 사용자 소유 구독은 변경하지 않는다.
     * 이미 비활성화된 구독은 변경 없이 0 을 반환한다 (멱등).</p>
     *
     * @param id     구독 ID
     * @param userId 소유 사용자 ID
     * @param now    비활성화 기준 시각
     * @return 변경된 row 수 (0 또는 1)
     * @since 2026-05-07
     */
    @Modifying
    @Query("""
            UPDATE PushSubscription p
               SET p.disabledAt = :now,
                   p.updatedAt  = :now
             WHERE p.id = :id
               AND p.userId = :userId
               AND p.disabledAt IS NULL
            """)
    int markDisabled(
            @Param("id") UUID id,
            @Param("userId") UUID userId,
            @Param("now") OffsetDateTime now);

    /**
     * id 기준으로 활성 구독을 소프트 삭제한다 (owner 검증 없음).
     *
     * <p>404 / 410 응답 수신 시 sender 가 owner 정보 없이 호출한다.</p>
     *
     * @param id  구독 ID
     * @param now 비활성화 기준 시각
     * @return 변경된 row 수 (0 또는 1)
     * @since 2026-05-07
     */
    @Modifying
    @Query("""
            UPDATE PushSubscription p
               SET p.disabledAt = :now,
                   p.updatedAt  = :now
             WHERE p.id = :id
               AND p.disabledAt IS NULL
            """)
    int markDisabledById(@Param("id") UUID id, @Param("now") OffsetDateTime now);

    /**
     * 만료된 활성 구독을 일괄 소프트 삭제한다.
     *
     * <p>cleanup batch 가 주기적으로 호출한다.</p>
     *
     * @param now 만료 기준 시각
     * @return 변경된 row 수
     * @since 2026-05-07
     */
    @Modifying
    @Query("""
            UPDATE PushSubscription p
               SET p.disabledAt = :now,
                   p.updatedAt  = :now
             WHERE p.disabledAt IS NULL
               AND p.expiresAt IS NOT NULL
               AND p.expiresAt < :now
            """)
    int markDisabledForExpired(@Param("now") OffsetDateTime now);

    /**
     * 발송 성공 시 failure_count 를 0 으로 초기화한다.
     *
     * <p>{@code failureCount > 0} 조건으로 불필요한 UPDATE 를 회피한다.</p>
     *
     * @param id  구독 ID
     * @param now 초기화 기준 시각
     * @return 변경된 row 수 (0 또는 1)
     * @since 2026-05-07
     */
    @Modifying
    @Query("""
            UPDATE PushSubscription p
               SET p.failureCount = 0,
                   p.lastFailedAt = null,
                   p.updatedAt    = :now
             WHERE p.id = :id
               AND p.disabledAt IS NULL
               AND p.failureCount > 0
            """)
    int resetFailure(@Param("id") UUID id, @Param("now") OffsetDateTime now);

    /**
     * 발송 실패 시 failure_count 를 증가시키고 임계치 도달 시 비활성화한다.
     *
     * <p>단일 UPDATE 로 atomic 처리하여 race condition 없이 임계치 도달 여부를 판단한다.</p>
     *
     * @param id        구독 ID
     * @param now       실패 기준 시각
     * @param threshold 자동 비활성화 임계치
     * @return 변경된 row 수 (0 또는 1)
     * @since 2026-05-07
     */
    @Modifying
    @Query("""
            UPDATE PushSubscription p
               SET p.failureCount  = p.failureCount + 1,
                   p.lastFailedAt  = :now,
                   p.disabledAt    = CASE
                                        WHEN p.failureCount + 1 >= :threshold THEN :now
                                        ELSE p.disabledAt
                                     END,
                   p.updatedAt     = :now
             WHERE p.id = :id
               AND p.disabledAt IS NULL
            """)
    int incrementFailureAndDisableIfThreshold(
            @Param("id") UUID id,
            @Param("now") OffsetDateTime now,
            @Param("threshold") int threshold);
}
