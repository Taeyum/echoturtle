package kr.echoturtle.user.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.user.domain.UserGuestClaim;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * {@link UserGuestClaim} JPA 레포지토리.
 *
 * <p>idempotency 확인을 위한 (userId, guestUserId) 조합 조회를 제공한다.</p>
 *
 * @since 2026-05-19
 */
public interface UserGuestClaimRepository extends JpaRepository<UserGuestClaim, UUID> {

    /**
     * (userId, guestUserId) 조합으로 기존 흡수 이력을 조회한다.
     *
     * @param userId      자격을 흡수한 등록 사용자 ID
     * @param guestUserId 흡수된 게스트 사용자 ID
     * @return 기존 이력 (없으면 empty)
     */
    Optional<UserGuestClaim> findByUserIdAndGuestUserId(UUID userId, UUID guestUserId);
}
