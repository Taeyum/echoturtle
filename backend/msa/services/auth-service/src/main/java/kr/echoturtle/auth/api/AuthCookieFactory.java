package kr.echoturtle.auth.api;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Auth 도메인에서 발급하는 쿠키를 단일 출처로 조립한다.
 *
 * <p>쿠키 속성(Secure / HttpOnly / SameSite / Path / Max-Age) 을 이 클래스에 집중한다.
 * Gateway 인증 SoT 인 {@code AUTH_SESSION} HttpOnly 쿠키도 이 클래스에서 관리한다.</p>
 *
 * @since 2026-05-10
 */
@Component
public class AuthCookieFactory {

    /** Gateway 인증 쿠키 이름 — Gateway JwtAuthGlobalFilter 와 동일해야 한다. */
    public static final String AUTH_SESSION_COOKIE_NAME = "AUTH_SESSION";

    /** 게스트 세션 쿠키 이름. */
    public static final String GUEST_COOKIE_NAME = "GUEST_SESSION";

    /** Refresh Token 쿠키 이름. */
    public static final String REFRESH_COOKIE_NAME = "REFRESH_TOKEN";

    /** Refresh Token 쿠키 Path — Refresh endpoint 와 정확히 일치. */
    public static final String REFRESH_COOKIE_PATH = "/api/v1/auth/token/refresh";

    private final long accessTtlSeconds;
    private final long refreshTtlSeconds;
    private final boolean cookieSecure;

    /**
     * AuthCookieFactory 를 생성한다.
     *
     * @param accessTtlSeconds  Access Token TTL (초, {@code app.security.jwt.access-ttl-seconds} 주입)
     * @param refreshTtlSeconds Refresh Token TTL (초, {@code app.security.jwt.refresh-ttl-seconds} 주입)
     * @param cookieSecure      쿠키 Secure 속성 ({@code cookie.secure} 프로퍼티 주입)
     */
    public AuthCookieFactory(
            @Value("${app.security.jwt.access-ttl-seconds}") final long accessTtlSeconds,
            @Value("${app.security.jwt.refresh-ttl-seconds}") final long refreshTtlSeconds,
            @Value("${cookie.secure:false}") final boolean cookieSecure
    ) {
        this.accessTtlSeconds = accessTtlSeconds;
        this.refreshTtlSeconds = refreshTtlSeconds;
        this.cookieSecure = cookieSecure;
    }

    /**
     * Gateway 가 검증하는 {@code AUTH_SESSION} HttpOnly 쿠키를 생성한다.
     *
     * <p>SameSite=Lax, Path=/ 로 설정하여 모든 first-party 요청에 포함된다.
     * Gateway {@code JwtAuthGlobalFilter} 가 이 쿠키를 읽어 JWT 를 검증한다.</p>
     *
     * @param jwt Access Token JWT 문자열
     * @return AUTH_SESSION 발급 쿠키
     */
    public ResponseCookie buildAuthSessionCookie(final String jwt) {
        return ResponseCookie.from(AUTH_SESSION_COOKIE_NAME, jwt)
                .path("/")
                .httpOnly(true)
                .secure(this.cookieSecure)
                .sameSite("Lax")
                .maxAge(Duration.ofSeconds(this.accessTtlSeconds))
                .build();
    }

    /**
     * {@code AUTH_SESSION} 쿠키를 즉시 만료시키는 {@link ResponseCookie} 를 생성한다.
     *
     * @return Max-Age=0 이 설정된 AUTH_SESSION 만료 쿠키
     */
    public ResponseCookie buildExpireAuthSessionCookie() {
        return ResponseCookie.from(AUTH_SESSION_COOKIE_NAME, "")
                .path("/")
                .httpOnly(true)
                .secure(this.cookieSecure)
                .sameSite("Lax")
                .maxAge(0)
                .build();
    }

    /**
     * GUEST_SESSION 쿠키를 즉시 만료시키는 {@link ResponseCookie} 를 생성한다.
     *
     * @return Max-Age=0 이 설정된 GUEST_SESSION 만료 쿠키
     */
    public ResponseCookie buildExpireGuestCookie() {
        return ResponseCookie.from(GUEST_COOKIE_NAME, "")
                .path("/")
                .httpOnly(true)
                .secure(true)
                .sameSite("Lax")
                .maxAge(0)
                .build();
    }

    /**
     * Refresh Token 을 담은 발급용 {@link ResponseCookie} 를 생성한다.
     *
     * @param jwt Refresh Token JWT 문자열
     * @return Refresh Token 발급 쿠키
     */
    public ResponseCookie buildRefreshCookie(final String jwt) {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, jwt)
                .path(REFRESH_COOKIE_PATH)
                .httpOnly(true)
                .secure(this.cookieSecure)
                .sameSite("Strict")
                .maxAge(Duration.ofSeconds(this.refreshTtlSeconds))
                .build();
    }

    /**
     * Refresh Token 쿠키를 즉시 만료시키는 {@link ResponseCookie} 를 생성한다.
     *
     * @return Max-Age=0 이 설정된 Refresh Token 만료 쿠키
     */
    public ResponseCookie buildExpireRefreshCookie() {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .path(REFRESH_COOKIE_PATH)
                .httpOnly(true)
                .secure(this.cookieSecure)
                .sameSite("Strict")
                .maxAge(0)
                .build();
    }
}
