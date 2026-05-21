package kr.echoturtle.monolithicapp.user.infrastructure.persistence;

import kr.echoturtle.monolithicapp.user.domain.UserOAuthLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * {@link UserOAuthLink} 엔티티 JPA 리포지토리.
 *
 * <p>OAuth 재로그인 시 (provider, externalId) 조합으로 기존 연결을 조회하여
 * 중복 사용자 생성을 방지한다 (Issue #13 리뷰어 Mi-3 우려 해소).</p>
 *
 * @since 2026-04-23
 */
public interface UserOAuthLinkRepository extends JpaRepository<UserOAuthLink, UUID> {

    /**
     * OAuth provider와 외부 사용자 ID로 연결 정보를 조회한다.
     *
     * @param provider   OAuth provider 식별자 (KAKAO/GOOGLE/NAVER)
     * @param externalId OAuth provider 측 사용자 ID
     * @return 해당 조합의 연결 정보 (없으면 empty)
     */
    Optional<UserOAuthLink> findByProviderAndExternalId(String provider, String externalId);
}
