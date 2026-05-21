package kr.echoturtle.auth.application;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import kr.echoturtle.auth.application.dto.AuthSessionResponse;
import kr.echoturtle.auth.application.dto.OAuthLoginResult;
import kr.echoturtle.auth.domain.OAuthClient;
import kr.echoturtle.auth.domain.OAuthClientRegistry;
import kr.echoturtle.auth.domain.OAuthUserInfo;
import kr.echoturtle.auth.infrastructure.jwt.IssuedRefresh;
import kr.echoturtle.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.auth.infrastructure.jwt.JwtTokenIssuer;
import kr.echoturtle.auth.infrastructure.kafka.AuthEventPublisher;
import kr.echoturtle.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.auth.infrastructure.user.UserContext;
import kr.echoturtle.auth.infrastructure.user.UserServiceClient;
import kr.echoturtle.auth.infrastructure.user.UserServiceUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * OAuth Authorization Code → JWT 발급 유스케이스.
 *
 * <p>처리 흐름:</p>
 * <ol>
 *   <li>provider 검증 + token exchange (외부 HTTP — 트랜잭션 밖에서 수행)</li>
 *   <li>user-service promote/create 동기 호출로 실제 userId/role/accountState 획득</li>
 *   <li>Access/Refresh JWT 발급 + RefreshTokenStore family 등록 (Redis)</li>
 *   <li>auth.login.v1 이벤트 발행 (Outbox 패턴)</li>
 * </ol>
 *
 * <p>트랜잭션 경계 설계: 외부 HTTP 호출을 수행하므로 {@code @Transactional} 을 선언하지 않는다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OAuthLoginUseCase {

    private final OAuthClientRegistry registry;
    private final JwtTokenIssuer issuer;
    private final RefreshTokenStore rtStore;
    private final AuthEventPublisher eventPublisher;
    private final JwtKeyProperties jwtKeyProperties;
    private final UserServiceClient userServiceClient;

    /**
     * OAuth 콜백을 처리하여 로그인 결과를 반환한다.
     *
     * <p>반환된 {@link OAuthLoginResult#newRefreshToken()} 은 Cookie 부착 전용이며
     * 응답 body 에 포함하지 않는다.</p>
     *
     * <p>guest 세션이 있으면 user-service 에 promote 를 요청하고, 없으면 신규 사용자를 생성한다.
     * user-service 응답의 {@code userId} 가 JWT {@code sub} 클레임이 된다.</p>
     *
     * @param provider           OAuth provider 식별자 (대소문자 무관)
     * @param code               authorization code
     * @param redirectUri        리다이렉트 URI
     * @param currentGuestUserId 현재 세션의 게스트 사용자 ID (게스트 세션 없으면 null)
     * @return 세션 응답 DTO 와 새 Refresh Token 을 포함한 로그인 결과
     * @throws kr.echoturtle.common.web.BusinessException   지원하지 않는 provider 또는 OAuth 교환 실패 시
     * @throws kr.echoturtle.auth.application.UserServiceUnavailableException user-service 호출 실패 시
     * @since 2026-05-10
     */
    public OAuthLoginResult login(
            final String provider,
            final String code,
            final String redirectUri,
            final UUID currentGuestUserId
    ) {
        // 1. provider 검증 + token exchange (외부 HTTP — 트랜잭션 밖)
        final OAuthClient client = this.registry.resolve(provider);
        final OAuthUserInfo info = client.exchange(code, redirectUri);

        // 2. user-service promote/create 동기 호출 — 실제 userId/role/accountState 획득
        //    info.email() 은 provider 가 동의 응답에 포함했을 때만 non-null. user-service 는
        //    REGISTERED 분기 DB CHECK 제약(email IS NOT NULL) 충족을 위해 email 누락 시 거절한다.
        final UserContext userContext;
        try {
            userContext = this.userServiceClient.promoteOrCreate(
                    currentGuestUserId,
                    info.provider(),
                    info.externalId(),
                    info.email(),
                    info.nickname()
            );
        } catch (final UserServiceUnavailableException ex) {
            throw new kr.echoturtle.auth.application.UserServiceUnavailableException(ex.getMessage(), ex);
        }
        final boolean wasGuest = currentGuestUserId != null;

        // 3. JWT 발급 (access + refresh + family) — Redis 작업
        final String access = this.issuer.issueAccess(
                userContext.userId(),
                userContext.role(),
                userContext.accountState(),
                currentGuestUserId
        );
        final UUID familyId = UUID.randomUUID();
        final IssuedRefresh refresh = this.issuer.issueRefresh(userContext.userId(), familyId);
        this.rtStore.createFamily(
                familyId,
                refresh.jti(),
                userContext.userId(),
                Duration.between(Instant.now(), refresh.expiresAt())
        );

        // 4. auth.login.v1 이벤트 발행 (트랜잭션 밖 — Outbox 패턴)
        this.eventPublisher.publishLoginEvent(userContext.userId(), info.provider(), info.externalId());

        // 앱 nickname 의 SoT 는 user-service DB(userContext.nickname()).
        // OAuth provider 응답의 info.nickname() 은 provider 프로필 표시 이름이며 scope
        // 미동의 시 blank/null 이 될 수 있어 PROFILE_SETUP_REQUIRED 판단 근거로 부적합.
        final String signupStatus = (userContext.nickname() == null || userContext.nickname().isBlank())
                ? "PROFILE_SETUP_REQUIRED" : "ACTIVE";
        final List<String> requiredActions = "PROFILE_SETUP_REQUIRED".equals(signupStatus)
                ? List.of("SET_NICKNAME") : List.of();

        final AuthSessionResponse.UserResponse user = new AuthSessionResponse.UserResponse(
                userContext.userId(),
                userContext.accountState(),
                userContext.role(),
                userContext.guestId(),
                userContext.email(),
                userContext.nickname(),
                userContext.profileImageUrl(),
                userContext.promotedAt(),
                userContext.anonymizedAt(),
                userContext.lastActiveAt(),
                userContext.createdAt()
        );
        final AuthSessionResponse sessionResponse = new AuthSessionResponse(
                userContext.userId(),
                user,
                access,
                "Bearer",
                this.jwtKeyProperties.accessTtlSeconds(),
                userContext.wasNewlyCreated(),
                signupStatus,
                requiredActions,
                new AuthSessionResponse.OAuthProfile(info.nickname(), info.provider()),
                wasGuest
        );
        return new OAuthLoginResult(sessionResponse, refresh.token(), wasGuest);
    }
}
