package kr.echoturtle.auth.infrastructure.persistence;

import kr.echoturtle.auth.domain.RefreshTokenFamily;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * {@link RefreshTokenFamily} JPA 리포지토리.
 *
 * <p>family 단위 revoke 와 사용자별 family 조회를 제공한다.</p>
 *
 * @since 2026-05-10
 */
public interface RefreshTokenFamilyRepository extends JpaRepository<RefreshTokenFamily, UUID> {

    /**
     * 사용자의 모든 유효한 family 목록을 반환한다.
     *
     * @param userId 사용자 ID
     * @return 유효한 family 목록
     */
    List<RefreshTokenFamily> findAllByUserIdAndRevokedAtIsNull(UUID userId);

    /**
     * 사용자의 모든 family 를 일괄 revoke 처리한다.
     *
     * @param userId    대상 사용자 ID
     * @param revokedAt revoke 시각
     * @return 처리된 행 수
     */
    @Modifying
    @Query("UPDATE RefreshTokenFamily f SET f.revokedAt = :revokedAt WHERE f.userId = :userId AND f.revokedAt IS NULL")
    int revokeAllByUserId(@Param("userId") UUID userId, @Param("revokedAt") OffsetDateTime revokedAt);
}
