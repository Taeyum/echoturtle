package kr.echoturtle.monolithicapp.auth.api;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import kr.echoturtle.monolithicapp.auth.api.dto.AuthSessionResponse;
import kr.echoturtle.monolithicapp.auth.api.dto.ClaimResponse;
import kr.echoturtle.monolithicapp.auth.api.dto.LogoutRequest;
import kr.echoturtle.monolithicapp.auth.api.dto.OAuthLoginRequest;
import kr.echoturtle.monolithicapp.auth.api.dto.TokenRefreshRequest;
import kr.echoturtle.monolithicapp.auth.api.dto.TokenRefreshResponse;
import kr.echoturtle.monolithicapp.auth.application.AuthClaimService;
import kr.echoturtle.monolithicapp.auth.application.LogoutService;
import kr.echoturtle.monolithicapp.auth.application.OAuthLoginUseCase;
import kr.echoturtle.monolithicapp.auth.application.TokenRefreshUseCase;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.GuestPrincipal;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * 인증 외부 엔드포인트.
 *
 * <ul>
 *   <li>POST /api/v1/auth/oauth/{provider}/callback — OAuth 콜백 처리 (게스트 promote 또는 신규 등록)</li>
 *   <li>POST /api/v1/auth/token/refresh — Access Token 갱신 (Refresh Token Rotation)</li>
 *   <li>DELETE /api/v1/auth/token/refresh — 로그아웃 canonical (Refresh Cookie path 정확 매칭)</li>
 *   <li>DELETE /api/v1/auth/sessions/current — 로그아웃 legacy alias (Cookie + body fallback)</li>
 *   <li>POST /api/v1/auth/guest/claim — USER 토큰 + 게스트 쿠키 동시 보유 시 자격 흡수</li>
 * </ul>
 *
 * <p>설계 근거: API spec 100_auth-service-design-v4, docs/03_security.md §9</p>
 *
 * @since 2026-04-23
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final OAuthLoginUseCase oauthLogin;
    private final TokenRefreshUseCase tokenRefresh;
    private final LogoutService logout;
    private final AuthClaimService claim;
    private final AuthCookieFactory cookieFactory;
    private final RefreshTokenCookieResolver refreshCookieResolver;
    private final Counter legacyLogoutCounter;

    /**
     * AuthController 를 생성하고 legacy logout 카운터를 등록한다.
     *
     * @param oauthLogin            OAuth 로그인 유스케이스
     * @param tokenRefresh          Access Token 갱신 유스케이스
     * @param logout                로그아웃 서비스
     * @param claim                 게스트 자격 흡수 서비스
     * @param cookieFactory         쿠키 조립 팩토리
     * @param refreshCookieResolver Refresh Token Cookie/body 추출기
     * @param meterRegistry         Micrometer 레지스트리
     */
    public AuthController(
            final OAuthLoginUseCase oauthLogin,
            final TokenRefreshUseCase tokenRefresh,
            final LogoutService logout,
            final AuthClaimService claim,
            final AuthCookieFactory cookieFactory,
            final RefreshTokenCookieResolver refreshCookieResolver,
            final MeterRegistry meterRegistry) {
        this.oauthLogin = oauthLogin;
        this.tokenRefresh = tokenRefresh;
        this.logout = logout;
        this.claim = claim;
        this.cookieFactory = cookieFactory;
        this.refreshCookieResolver = refreshCookieResolver;
        this.legacyLogoutCounter = Counter.builder("auth.legacy_logout_endpoint_count")
                .description("legacy DELETE /sessions/current 호출 횟수 — canonical 전환 진입 조건 검증용")
                .register(meterRegistry);
    }

    /**
     * OAuth Authorization Code 콜백을 처리하여 JWT를 발급한다.
     *
     * <p>게스트 세션이 있으면 promote, 없으면 신규 등록 회원을 생성한다.
     * 모든 정상 콜백에서 Refresh Token을 HttpOnly Cookie(REFRESH_TOKEN)로 부착한다.
     * {@code invalidateGuestSession=true}이면 GUEST_SESSION 만료 쿠키를 추가로 부착한다.</p>
     *
     * @param provider  OAuth provider 식별자 (kakao/google 등, 대소문자 무관)
     * @param req       OAuthLoginRequest (authorizationCode, redirectUri, deviceId)
     * @param principal SecurityContext의 principal (GuestPrincipal 또는 null)
     * @param response  Set-Cookie 응답 헤더 처리용
     * @return 세션 응답 (AuthSessionResponse)
     * @since 2026-04-23
     */
    @PostMapping("/oauth/{provider}/callback")
    public ResponseEntity<AuthSessionResponse> oauthCallback(
            @PathVariable final String provider,
            @Valid @RequestBody final OAuthLoginRequest req,
            @AuthenticationPrincipal final Object principal,
            final HttpServletResponse response) {
        final UUID guestUserId = (principal instanceof GuestPrincipal gp) ? gp.userId() : null;
        final AuthSessionResponse body = this.oauthLogin.login(provider, req, guestUserId);
        response.addHeader("Set-Cookie", this.cookieFactory.buildRefreshCookie(body.refreshToken()).toString());
        if (body.invalidateGuestSession()) {
            response.addHeader("Set-Cookie", this.cookieFactory.buildExpireGuestCookie().toString());
        }
        return ResponseEntity.ok(body);
    }

    /**
     * Refresh Token으로 Access Token을 갱신한다 (Refresh Token Rotation).
     *
     * <p>Cookie 우선 → body fallback 순으로 Refresh Token을 추출한다.
     * 둘 다 부재하면 {@link BusinessException}({@link AuthErrorCode#REFRESH_TOKEN_FORMAT})을 던진다.
     * 정상 회전 시 새 Refresh Token을 sliding TTL Set-Cookie로 응답에 부착한다.</p>
     *
     * @param req     TokenRefreshRequest — null 허용 (Cookie 단독 채널 지원)
     * @param httpReq Cookie 추출용 서블릿 요청
     * @param response Set-Cookie 응답 헤더 처리용
     * @return 갱신된 토큰 응답 (TokenRefreshResponse)
     * @throws BusinessException Cookie / body 모두 부재 시 REFRESH_TOKEN_FORMAT, 재사용 감지 시 REFRESH_TOKEN_REUSE
     * @since 2026-04-23
     */
    @PostMapping("/token/refresh")
    public ResponseEntity<TokenRefreshResponse> refresh(
            @RequestBody(required = false) final TokenRefreshRequest req,
            final HttpServletRequest httpReq,
            final HttpServletResponse response) {
        final String bodyToken = (req == null) ? null : req.refreshToken();
        final String token = this.refreshCookieResolver.resolve(httpReq, bodyToken);
        if (token == null) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_FORMAT);
        }
        final TokenRefreshResponse body = this.tokenRefresh.refresh(token);
        response.addHeader("Set-Cookie",
                this.cookieFactory.buildRefreshCookie(body.refreshToken()).toString());
        return ResponseEntity.ok(body);
    }

    /**
     * canonical 로그아웃 엔드포인트 — Refresh Cookie path와 정확히 매칭하여 브라우저 자동 전송을 보장한다.
     *
     * <p>Cookie 부재 시 idempotent 처리(204 반환)하며, 변조 JWT 등 {@link BusinessException} 발생 시
     * family revoke 없이 만료 쿠키만 부착한 후 예외를 재전파한다.</p>
     *
     * @param httpReq  Cookie 추출용 서블릿 요청
     * @param response Set-Cookie 만료 헤더 부착용 서블릿 응답
     * @return 204 No Content
     * @throws BusinessException Refresh Token 형식·서명·만료 오류 시 (만료 쿠키 부착 후 전파)
     * @since 2026-04-29
     */
    @DeleteMapping("/token/refresh")
    public ResponseEntity<Void> logoutCanonical(
            final HttpServletRequest httpReq,
            final HttpServletResponse response) {
        final String token = this.refreshCookieResolver.resolve(httpReq, null);
        if (token == null) {
            return ResponseEntity.noContent().build();
        }
        try {
            this.logout.logout(token);
        } catch (BusinessException ex) {
            response.addHeader("Set-Cookie", this.cookieFactory.buildExpireRefreshCookie().toString());
            throw ex;
        }
        response.addHeader("Set-Cookie", this.cookieFactory.buildExpireRefreshCookie().toString());
        return ResponseEntity.noContent().build();
    }

    /**
     * legacy 로그아웃 엔드포인트 — 기존 /sessions/current 호환성 유지.
     *
     * <p>호출마다 {@code auth.legacy_logout_endpoint_count} 카운터를 증가시켜
     * canonical 전환 진입 조건을 모니터링한다.
     * Cookie + body fallback 방식으로 Refresh Token을 추출하며,
     * 양쪽 모두 부재 시 idempotent 처리(204 반환)한다.</p>
     *
     * @param req      LogoutRequest (refreshToken, null 허용)
     * @param httpReq  Cookie 추출용 서블릿 요청
     * @param response Set-Cookie 만료 헤더 부착용 서블릿 응답
     * @return 204 No Content
     * @throws BusinessException Refresh Token 형식·서명·만료 오류 시 (만료 쿠키 부착 후 전파)
     * @since 2026-04-29
     */
    @DeleteMapping("/sessions/current")
    public ResponseEntity<Void> logoutCurrent(
            @RequestBody(required = false) final LogoutRequest req,
            final HttpServletRequest httpReq,
            final HttpServletResponse response) {
        this.legacyLogoutCounter.increment();
        final String bodyToken = (req == null) ? null : req.refreshToken();
        final String token = this.refreshCookieResolver.resolve(httpReq, bodyToken);
        if (token == null) {
            return ResponseEntity.noContent().build();
        }
        try {
            this.logout.logout(token);
        } catch (BusinessException ex) {
            response.addHeader("Set-Cookie", this.cookieFactory.buildExpireRefreshCookie().toString());
            throw ex;
        }
        response.addHeader("Set-Cookie", this.cookieFactory.buildExpireRefreshCookie().toString());
        return ResponseEntity.noContent().build();
    }

    /**
     * USER 토큰과 GUEST_SESSION 쿠키를 동시에 보유한 경우 게스트 자격을 사용자에 흡수한다.
     *
     * @param user    인증된 사용자 principal (USER 토큰 필수)
     * @param request 게스트 쿠키 추출용
     * @param response Set-Cookie 응답 헤더 처리용
     * @return 자격 흡수 응답 (ClaimResponse)
     * @since 2026-04-23
     */
    @PostMapping("/guest/claim")
    public ResponseEntity<ClaimResponse> claimGuest(
            @AuthenticationPrincipal final UserPrincipal user,
            final HttpServletRequest request,
            final HttpServletResponse response) {
        final String cookieValue = readCookie(request, AuthCookieFactory.GUEST_COOKIE_NAME);
        final ClaimResponse body = this.claim.claim(user == null ? null : user.userId(), cookieValue);
        if (body.invalidateGuestSession()) {
            response.addHeader("Set-Cookie", this.cookieFactory.buildExpireGuestCookie().toString());
        }
        return ResponseEntity.ok(body);
    }

    /**
     * 요청에서 지정 이름의 쿠키 값을 추출한다.
     *
     * @param req  서블릿 요청
     * @param name 쿠키 이름
     * @return 쿠키 값 (없으면 null)
     */
    private static String readCookie(final HttpServletRequest req, final String name) {
        if (req.getCookies() == null) {
            return null;
        }
        for (final Cookie c : req.getCookies()) {
            if (name.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }
}
