package kr.echoturtle.monolithicapp.auth.api;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import org.springframework.stereotype.Component;

/**
 * Refresh Token 을 Cookie 에서 추출하는 단일 책임 컴포넌트.
 *
 * <p>Cookie 채널 단독으로 동작한다. Cookie 에 {@code REFRESH_TOKEN} 이 존재하면
 * 토큰 값을 반환하고 {@code auth.cookie_attempt_count} 카운터를 증가시킨다.
 * Cookie 가 없으면 null 을 반환한다.</p>
 *
 * <p>body fallback 분기 및 {@code auth.cookie.enabled} 토글은 제거되었다.
 * Cookie 단독 채널이 항상 활성화된다.</p>
 *
 * @since 2026-04-29
 */
@Component
public class RefreshTokenCookieResolver {

    private final Counter cookieAttemptCounter;

    /**
     * RefreshTokenCookieResolver 를 생성한다.
     *
     * @param registry Micrometer MeterRegistry
     */
    public RefreshTokenCookieResolver(final MeterRegistry registry) {
        this.cookieAttemptCounter = Counter.builder("auth.cookie_attempt_count")
                .description("Cookie 에서 Refresh Token 을 성공적으로 추출한 횟수")
                .register(registry);
    }

    /**
     * 요청 Cookie 에서 Refresh Token 을 추출한다.
     *
     * <p>Cookie 에 {@code REFRESH_TOKEN} 이 있으면 값을 반환하고 카운터를 1 증가시킨다.
     * Cookie 가 없으면 null 을 반환한다.</p>
     *
     * @param req 현재 HTTP 요청
     * @return 추출된 Refresh Token 문자열, Cookie 부재 시 null
     */
    public String resolve(final HttpServletRequest req) {
        final String cookieToken = this.extractCookieToken(req);
        if (cookieToken != null) {
            this.cookieAttemptCounter.increment();
            return cookieToken;
        }
        return null;
    }

    private String extractCookieToken(final HttpServletRequest req) {
        final Cookie[] cookies = req.getCookies();
        if (cookies == null) {
            return null;
        }
        for (final Cookie cookie : cookies) {
            if (AuthCookieFactory.REFRESH_COOKIE_NAME.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
