package kr.echoturtle.auth.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import kr.echoturtle.auth.api.dto.OAuthLoginRequest;
import kr.echoturtle.auth.application.LogoutService;
import kr.echoturtle.auth.application.OAuthLoginUseCase;
import kr.echoturtle.auth.application.TokenRefreshUseCase;
import kr.echoturtle.auth.application.dto.AuthSessionResponse;
import kr.echoturtle.auth.application.dto.OAuthLoginResult;
import kr.echoturtle.auth.application.dto.TokenRefreshResponse;
import kr.echoturtle.auth.application.dto.TokenRefreshResult;
import kr.echoturtle.common.web.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 인증 외부 엔드포인트.
 *
 * <p>monolithic-app 의 AuthController 와 1:1 호환 계약을 유지한다.
 * Gateway 인증 SoT 인 {@code AUTH_SESSION} HttpOnly 쿠키를 모든 인증 응답에 부착한다.</p>
 *
 * @since 2026-05-10
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final OAuthLoginUseCase oauthLogin;
    private final TokenRefreshUseCase tokenRefresh;
    private final LogoutService logout;
    private final AuthCookieFactory cookieFactory;
    private final RefreshTokenCookieResolver refreshCookieResolver;

    /**
     * OAuth Authorization Code 콜백을 처리하여 JWT 를 발급한다.
     *
     * <p>게스트 세션이 있으면 User Service promote 를 동기 호출하고, 없으면 신규 등록 회원을 생성한다.
     * Gateway 가 주입한 {@code X-Guest-Id} 헤더를 읽어 guest promotion 흐름을 트리거한다.
     * 모든 정상 콜백에서 {@code AUTH_SESSION} 과 {@code REFRESH_TOKEN} 을 HttpOnly Cookie 로 부착한다.</p>
     *
     * @param provider  OAuth provider 식별자 (kakao/google 등, 대소문자 무관)
     * @param req       OAuthLoginRequest (authorizationCode, redirectUri, deviceId)
     * @param guestId   Gateway 가 주입한 게스트 사용자 ID (게스트 세션 없으면 null)
     * @param response  Set-Cookie 응답 헤더 처리용
     * @return 세션 응답 (AuthSessionResponse)
     * @since 2026-05-10
     */
    @PostMapping("/oauth/{provider}/callback")
    public ResponseEntity<AuthSessionResponse> oauthCallback(
            @PathVariable final String provider,
            @Valid @RequestBody final OAuthLoginRequest req,
            @RequestHeader(value = "X-Guest-Id", required = false) final UUID guestId,
            final HttpServletResponse response
    ) {
        final OAuthLoginResult result = this.oauthLogin.login(
                provider, req.authorizationCode(), req.redirectUri(), guestId
        );
        response.addHeader("Set-Cookie",
                this.cookieFactory.buildAuthSessionCookie(result.response().accessToken()).toString());
        response.addHeader("Set-Cookie",
                this.cookieFactory.buildRefreshCookie(result.newRefreshToken()).toString());
        if (result.invalidateGuestSession()) {
            response.addHeader("Set-Cookie", this.cookieFactory.buildExpireGuestCookie().toString());
        }
        return ResponseEntity.ok(result.response());
    }

    /**
     * Refresh Token 으로 Access Token 을 갱신한다 (Refresh Token Rotation).
     *
     * <p>Cookie 에서 Refresh Token 을 추출하여 application 계층에 위임한다.
     * Cookie 부재 시 {@link TokenRefreshUseCase} 가 REFRESH_TOKEN_FORMAT 예외를 발생시킨다.
     * 갱신 성공 시 새 {@code AUTH_SESSION} 과 {@code REFRESH_TOKEN} 을 재발급한다.</p>
     *
     * @param httpReq  Cookie 추출용 서블릿 요청
     * @param response Set-Cookie 응답 헤더 처리용
     * @return 갱신된 토큰 응답 (TokenRefreshResponse)
     * @throws BusinessException Cookie 부재·재사용 감지·형식 오류 시
     * @since 2026-05-10
     */
    @PostMapping("/token/refresh")
    public ResponseEntity<TokenRefreshResponse> refresh(
            final HttpServletRequest httpReq,
            final HttpServletResponse response
    ) {
        final String token = this.refreshCookieResolver.resolve(httpReq);
        final TokenRefreshResult result = this.tokenRefresh.refresh(token);
        response.addHeader("Set-Cookie",
                this.cookieFactory.buildAuthSessionCookie(result.response().accessToken()).toString());
        response.addHeader("Set-Cookie",
                this.cookieFactory.buildRefreshCookie(result.newRefreshToken()).toString());
        return ResponseEntity.ok(result.response());
    }

    /**
     * 로그아웃 엔드포인트 — Refresh Cookie path 와 정확히 매칭하여 브라우저 자동 전송을 보장한다.
     *
     * <p>Cookie 부재 시 idempotent 처리(204 반환)한다.
     * 변조 JWT 등 {@link BusinessException} 발생 시 {@code AUTH_SESSION} / {@code REFRESH_TOKEN}
     * 만료 쿠키만 부착 후 예외를 재전파한다.</p>
     *
     * @param httpReq  Cookie 추출용 서블릿 요청
     * @param response Set-Cookie 만료 헤더 부착용 서블릿 응답
     * @return 204 No Content
     * @throws BusinessException Refresh Token 형식·서명·만료 오류 시 (만료 쿠키 부착 후 전파)
     * @since 2026-05-10
     */
    @DeleteMapping("/token/refresh")
    public ResponseEntity<Void> logoutCanonical(
            final HttpServletRequest httpReq,
            final HttpServletResponse response
    ) {
        final String token = this.refreshCookieResolver.resolve(httpReq);
        if (token == null) {
            response.addHeader("Set-Cookie", this.cookieFactory.buildExpireAuthSessionCookie().toString());
            response.addHeader("Set-Cookie", this.cookieFactory.buildExpireRefreshCookie().toString());
            return ResponseEntity.noContent().build();
        }
        try {
            this.logout.logout(token);
        } catch (final BusinessException ex) {
            response.addHeader("Set-Cookie", this.cookieFactory.buildExpireAuthSessionCookie().toString());
            response.addHeader("Set-Cookie", this.cookieFactory.buildExpireRefreshCookie().toString());
            throw ex;
        }
        response.addHeader("Set-Cookie", this.cookieFactory.buildExpireAuthSessionCookie().toString());
        response.addHeader("Set-Cookie", this.cookieFactory.buildExpireRefreshCookie().toString());
        return ResponseEntity.noContent().build();
    }
}
