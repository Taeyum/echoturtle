package kr.echoturtle.monolithicapp.auth.api;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Refresh Token 을 요청에서 추출하는 단일 책임 컴포넌트.
 *
 * <p>{@code auth.cookie.enabled} 토글이 {@code true}이면 Cookie 우선 → body fallback 순으로 추출하고,
 * {@code false}이면 body 단독 경로(롤백 모드)로 동작한다.</p>
 *
 * <p>추출 시도마다 세 가지 Micrometer Counter 중 하나를 증가시켜 운영 가시성을 제공한다:
 * {@code auth.cookie_attempt_count}, {@code auth.refresh_body_attempt_count},
 * {@code auth.both_absent_count}.</p>
 *
 * @since 2026-04-29
 */
@Component
public class RefreshTokenCookieResolver {

    private final boolean cookieEnabled;
    private final Counter cookieAttemptCounter;
    private final Counter bodyAttemptCounter;
    private final Counter bothAbsentCounter;

    /**
     * RefreshTokenCookieResolver 를 생성한다.
     *
     * @param cookieEnabled Cookie 우선 모드 활성화 여부 ({@code auth.cookie.enabled} 프로퍼티, 기본 {@code true})
     * @param registry      Micrometer MeterRegistry
     */
    public RefreshTokenCookieResolver(
            @Value("${auth.cookie.enabled:true}") final boolean cookieEnabled,
            final MeterRegistry registry) {
        this.cookieEnabled = cookieEnabled;
        this.cookieAttemptCounter = Counter.builder("auth.cookie_attempt_count")
                .description("Cookie 에서 Refresh Token 을 성공적으로 추출한 횟수")
                .register(registry);
        this.bodyAttemptCounter = Counter.builder("auth.refresh_body_attempt_count")
                .description("Request body 에서 Refresh Token 을 추출한 횟수")
                .register(registry);
        this.bothAbsentCounter = Counter.builder("auth.both_absent_count")
                .description("Cookie 와 body 양쪽 모두에 Refresh Token 이 없는 횟수")
                .register(registry);
    }

    /**
     * Refresh Token 을 우선순위에 따라 추출한다.
     *
     * <p>토글이 ON 이면 Cookie 우선 → body fallback → null 순으로 추출하고,
     * OFF 이면 body 만 반환한다 (롤백 경로).</p>
     *
     * @param req       현재 HTTP 요청
     * @param bodyToken 요청 본문에서 바인딩된 Refresh Token 문자열 (없으면 null)
     * @return 추출된 Refresh Token 문자열, 없으면 null
     */
    public String resolve(final HttpServletRequest req, final String bodyToken) {
        if (!this.cookieEnabled) {
            return this.resolveBodyOnly(bodyToken);
        }
        return this.resolveCookieFirst(req, bodyToken);
    }

    private String resolveBodyOnly(final String bodyToken) {
        if (bodyToken != null && !bodyToken.isBlank()) {
            this.bodyAttemptCounter.increment();
            return bodyToken;
        }
        this.bothAbsentCounter.increment();
        return null;
    }

    private String resolveCookieFirst(final HttpServletRequest req, final String bodyToken) {
        final String cookieToken = this.extractCookieToken(req);
        if (cookieToken != null) {
            this.cookieAttemptCounter.increment();
            return cookieToken;
        }
        if (bodyToken != null && !bodyToken.isBlank()) {
            this.bodyAttemptCounter.increment();
            return bodyToken;
        }
        this.bothAbsentCounter.increment();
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
