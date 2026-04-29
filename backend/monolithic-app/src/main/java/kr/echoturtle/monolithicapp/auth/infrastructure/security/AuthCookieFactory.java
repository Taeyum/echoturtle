package kr.echoturtle.monolithicapp.auth.infrastructure.security;

import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Auth 도메인에서 발급하는 쿠키를 단일 출처로 조립한다.
 *
 * <p>쿠키 속성(Secure / HttpOnly / SameSite / Path / Max-Age)을 이 클래스에 집중하여,
 * MSA 전환 시 gateway filter로 이전할 때 변경 범위를 최소화한다.</p>
 *
 * <p>topology 정책: monolithic-app 단계에서는 Auth controller가 직접 부착한다.
 * MSA 전환 후 API gateway 도입 시점에 본 헬퍼를 gateway filter로 이전한다
 * (ADR auth-set-cookie-gateway-vs-edge-adapter Option A → Option B 단계 이관).</p>
 *
 * <p>{@link ExpireRefreshCookieProvider}를 구현하여 {@code common} 계층에서 역방향 의존 없이
 * Refresh Token 만료 쿠키를 요청할 수 있도록 의존성을 역전한다.</p>
 *
 * @since 2026-04-26
 */
@Component
public class AuthCookieFactory implements ExpireRefreshCookieProvider {

    /** 게스트 세션 쿠키 이름. */
    public static final String GUEST_COOKIE_NAME = "GUEST_SESSION";

    /** Refresh Token 쿠키 이름. */
    public static final String REFRESH_COOKIE_NAME = "REFRESH_TOKEN";

    /**
     * Refresh Token 쿠키 Path.
     *
     * <p>Refresh endpoint 의 정확 매칭 path 로 고정하여 다른 경로에는 전송되지 않도록 한다.
     * 만료 쿠키도 동일 path 로 부착해야 브라우저가 매칭하여 삭제 처리한다.</p>
     */
    public static final String REFRESH_COOKIE_PATH = "/api/v1/auth/token/refresh";

    private final JwtKeyProperties jwtKeyProperties;

    private final boolean cookieSecure;

    /**
     * AuthCookieFactory 를 생성한다.
     *
     * @param jwtKeyProperties JWT TTL 등 키 속성 (Refresh TTL 사용)
     * @param cookieSecure     쿠키 Secure 속성 ({@code cookie.secure} 프로퍼티 주입, dev=false / prod=true)
     */
    public AuthCookieFactory(final JwtKeyProperties jwtKeyProperties,
                             @Value("${cookie.secure}") final boolean cookieSecure) {
        this.jwtKeyProperties = jwtKeyProperties;
        this.cookieSecure = cookieSecure;
    }

    /**
     * GUEST_SESSION 쿠키를 즉시 만료시키는 {@link ResponseCookie}를 생성한다.
     *
     * <p>Max-Age=0으로 설정하여 브라우저가 해당 쿠키를 즉시 삭제하도록 지시한다.</p>
     *
     * @return Max-Age=0이 설정된 GUEST_SESSION 만료 쿠키
     * @since 2026-04-26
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
     * Refresh Token 을 담은 발급용 {@link ResponseCookie}를 생성한다.
     *
     * <p>Path 는 Refresh endpoint ({@value #REFRESH_COOKIE_PATH}) 와 정확히 일치시켜
     * 브라우저가 다른 경로로 Refresh Token 을 전송하지 않도록 제한한다.
     * Domain 은 지정하지 않으며 (host-only) SameSite 는 Strict 로 고정한다.
     * Max-Age 는 {@code app.security.jwt.refresh-ttl-seconds} 를 sliding TTL 로 적용한다.</p>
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
                .maxAge(Duration.ofSeconds(this.jwtKeyProperties.refreshTtlSeconds()))
                .build();
    }

    /**
     * Refresh Token 쿠키를 즉시 만료시키는 {@link ResponseCookie}를 생성한다.
     *
     * <p>발급 쿠키와 path 가 정확히 일치해야 브라우저가 동일 쿠키로 매칭하여 삭제한다.
     * 그 외 속성도 발급 쿠키와 동일하게 유지한다.</p>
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
