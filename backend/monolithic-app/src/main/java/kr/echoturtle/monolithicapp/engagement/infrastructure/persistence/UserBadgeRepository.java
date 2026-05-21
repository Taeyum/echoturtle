package kr.echoturtle.monolithicapp.engagement.infrastructure.persistence;

import kr.echoturtle.monolithicapp.engagement.domain.UserBadge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 사용자 뱃지 JPA Repository.
 *
 * @since 2026-04-23
 */
public interface UserBadgeRepository extends JpaRepository<UserBadge, UUID> {

    /**
     * 사용자의 보유 뱃지 목록을 수여 일시 내림차순으로 반환한다.
     *
     * @param userId 사용자 ID
     * @return 사용자 뱃지 목록
     * @since 2026-04-23
     */
    List<UserBadge> findByUserIdOrderByAwardedAtDesc(UUID userId);

    /**
     * 사용자의 특정 뱃지 보유 여부를 확인한다 (중복 수여 방지).
     *
     * @param userId  사용자 ID
     * @param badgeId 뱃지 ID
     * @return 보유 여부
     * @since 2026-04-23
     */
    boolean existsByUserIdAndBadgeId(UUID userId, UUID badgeId);

    /**
     * 사용자가 보유한 뱃지 중 주어진 뱃지 ID 목록에 해당하는 항목을 반환한다.
     *
     * <p>단일 IN 쿼리로 조회하여 {@code existsByUserIdAndBadgeId} 반복 호출의 N+1 문제를 방지한다.</p>
     *
     * @param userId    사용자 ID
     * @param badgeIds  확인할 뱃지 ID 집합
     * @return 이미 보유한 사용자 뱃지 목록
     * @since 2026-05-08
     */
    List<UserBadge> findByUserIdAndBadgeIdIn(UUID userId, Collection<UUID> badgeIds);
}
