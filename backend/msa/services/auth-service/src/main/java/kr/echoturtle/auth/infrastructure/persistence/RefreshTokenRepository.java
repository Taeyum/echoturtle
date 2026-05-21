package kr.echoturtle.auth.infrastructure.persistence;

import kr.echoturtle.auth.domain.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * {@link RefreshToken} JPA 리포지토리.
 *
 * <p>jti 기반 조회와 family 단위 일괄 revoke 를 제공한다.</p>
 *
 * @since 2026-05-10
 */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    /**
     * family 내 모든 토큰을 일괄 revoke 처리한다.
     *
     * @param familyId  대상 family ID
     * @param revokedAt revoke 시각
     * @return 처리된 행 수
     */
    @Modifying
    @Query("UPDATE RefreshToken t SET t.revokedAt = :revokedAt WHERE t.family.id = :familyId AND t.revokedAt IS NULL")
    int revokeAllByFamilyId(@Param("familyId") UUID familyId, @Param("revokedAt") OffsetDateTime revokedAt);
}
