package kr.echoturtle.monolithicapp.auth.application;

import kr.echoturtle.monolithicapp.auth.api.dto.AuthSessionResponse;
import kr.echoturtle.monolithicapp.auth.api.dto.OAuthLoginRequest;
import kr.echoturtle.monolithicapp.auth.event.UserPromotedEvent;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.IssuedRefresh;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenIssuer;
import kr.echoturtle.monolithicapp.auth.infrastructure.persistence.RefreshTokenStore;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.domain.UserCreationOutcome;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * OAuth Authorization Code → User promote/createRegistered → JWT 발급 유스케이스.
 *
 * <p>처리 흐름:</p>
 * <ol>
 *   <li>provider 검증 + token exchange (외부 HTTP)</li>
 *   <li>UserService.findOrCreateOrPromote 호출: 게스트 세션 보유 시 승격, 없으면 신규 생성 또는 기존 회원 반환</li>
 *   <li>Access/Refresh JWT 발급 + RefreshTokenStore family 등록 (Redis)</li>
 *   <li>UserPromotedEvent 발행 (게스트 승격 경우)</li>
 * </ol>
 *
 * <p>트랜잭션 경계 설계: 본 유스케이스는 OAuth 서버에 외부 HTTP 호출을 수행하므로
 * {@code @Transactional}을 선언하지 않는다 (`transaction-management.md` §1 준수).
 * DB 쓰기는 {@link UserService} 구현체 내부에서 각자 트랜잭션을 연다.
 * Redis 작업({@link RefreshTokenStore#createFamily})과 이벤트 발행은 DB 트랜잭션 밖에서 수행된다.</p>
 *
 * <p>설계 근거: API spec 100_auth-service-design-v4 §1, docs/03_security.md §2.1</p>
 *
 * @since 2026-04-23
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OAuthLoginUseCase {

    private final OAuthClientRegistry registry;
    private final UserService userService;
    private final JwtTokenIssuer issuer;
    private final RefreshTokenStore rtStore;
    private final ApplicationEventPublisher events;
    private final JwtKeyProperties jwtKeyProperties;

    /**
     * OAuth 콜백을 처리하여 인증 세션 응답을 반환한다.
     *
     * @param provider           OAuth provider 식별자 (대소문자 무관)
     * @param req                OAuth 콜백 요청 (authorizationCode, redirectUri)
     * @param currentGuestUserId 현재 세션의 게스트 사용자 ID (게스트 세션 없으면 null)
     * @return 발급된 토큰과 사용자 정보를 포함한 세션 응답
     * @throws kr.echoturtle.monolithicapp.common.error.BusinessException 지원하지 않는 provider 또는 OAuth 교환 실패 시
     * @since 2026-04-23
     */
    public AuthSessionResponse login(final String provider, final OAuthLoginRequest req,
                                     final UUID currentGuestUserId) {
        // 1. provider 검증 + token exchange (외부 HTTP — 트랜잭션 밖에서 수행)
        final OAuthClient client = this.registry.resolve(provider);
        final OAuthUserInfo info = client.exchange(req.authorizationCode(), req.redirectUri());

        // 2. UserService 호출: 게스트 세션 보유 시 승격, 없으면 신규 생성 또는 기존 회원 반환
        //    (UserServiceImpl.findOrCreateOrPromote 내부에서 단일 @Transactional 경계를 연다)
        final UserCreationOutcome outcome = this.userService.findOrCreateOrPromote(
                info.email(), info.displayName(), info.provider(), info.externalId(), currentGuestUserId);
        final UserResponse user = outcome.user();
        final boolean wasGuest = currentGuestUserId != null;

        // 3. JWT 발급 (access + refresh + family) — Redis 작업, DB 트랜잭션 불필요
        final String access = this.issuer.issueAccess(user.id(), user.role(), user.accountState(), user.guestId());
        final UUID familyId = UUID.randomUUID();
        final IssuedRefresh refresh = this.issuer.issueRefresh(user.id(), familyId);
        this.rtStore.createFamily(familyId, refresh.jti(), user.id(),
                Duration.between(Instant.now(), refresh.expiresAt()));

        // 4. UserPromoted 이벤트 (downstream notification — in-process)
        if (wasGuest) {
            this.events.publishEvent(
                    new UserPromotedEvent(user.id(), "GUEST", "REGISTERED", user.guestId()));
        }

        // isNewUser: sealed outcome switch pattern matching 으로 결정 (default 분기 없음 — exhaustiveness 강제)
        final boolean isNewUser = switch (outcome) {
            case UserCreationOutcome.NewlyCreated c -> true;
            case UserCreationOutcome.PromotedFromGuest p -> true;
            case UserCreationOutcome.LoggedInExisting e -> false;
        };
        final String signupStatus = (user.displayName() == null || user.displayName().isBlank())
                ? "PROFILE_SETUP_REQUIRED" : "ACTIVE";
        final List<String> requiredActions = "PROFILE_SETUP_REQUIRED".equals(signupStatus)
                ? List.of("SET_NICKNAME") : List.of();

        return new AuthSessionResponse(
                user.id(), user,
                access, refresh.token(), "Bearer", this.jwtKeyProperties.accessTtlSeconds(),
                isNewUser, signupStatus, requiredActions,
                new AuthSessionResponse.Profile(info.displayName(), info.provider()),
                wasGuest);
    }
}
