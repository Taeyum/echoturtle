package kr.echoturtle.user.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import kr.echoturtle.user.domain.OAuthProvider;
import kr.echoturtle.user.domain.UserOAuthLink;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * UserOAuthLink Entity 저장소.
 *
 * <p>(provider, providerSub) 조합으로 기존 OAuth 연결을 조회하는 데 사용한다.
 * cross-domain FK가 없으므로 다른 서비스의 Repository와 연관되지 않는다.</p>
 *
 * @since 2026-05-10
 */
public interface UserOAuthLinkRepository extends JpaRepository<UserOAuthLink, UUID> {

    /**
     * OAuth 제공자와 sub claim으로 기존 연결을 조회한다.
     *
     * @param provider    OAuth 제공자
     * @param providerSub 제공자 sub claim
     * @return {@link Optional} OAuth 연결
     */
    Optional<UserOAuthLink> findByProviderAndProviderSub(OAuthProvider provider, String providerSub);

    /**
     * 특정 사용자의 모든 OAuth 연결을 조회한다.
     *
     * @param userId 사용자 ID
     * @return OAuth 연결 목록 (비어있으면 빈 목록)
     */
    List<UserOAuthLink> findAllByUserId(UUID userId);

    /**
     * 특정 사용자에게 해당 제공자의 연결이 이미 존재하는지 확인한다.
     *
     * @param userId   사용자 ID
     * @param provider OAuth 제공자
     * @return 연결이 존재하면 {@code true}
     */
    boolean existsByUserIdAndProvider(UUID userId, OAuthProvider provider);
}
