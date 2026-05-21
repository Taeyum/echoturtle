package kr.echoturtle.monolithicapp.auth.api;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link RefreshTokenCookieResolver} 단위 테스트.
 *
 * <p>Cookie 단독 추출 정책, 카운터 증가, Cookie 부재 시 null 반환을 검증한다.
 * body fallback 및 토글 분기는 제거되었으므로 해당 시나리오는 포함하지 않는다.</p>
 *
 * @since 2026-04-29
 */
@DisplayName("RefreshTokenCookieResolver")
class RefreshTokenCookieResolverTest {

    private static final String COOKIE_TOKEN = "cookie-refresh-token";

    private SimpleMeterRegistry registry;
    private RefreshTokenCookieResolver resolver;

    @BeforeEach
    void setUp() {
        this.registry = new SimpleMeterRegistry();
        this.resolver = new RefreshTokenCookieResolver(this.registry);
    }

    private double counterValue(final String name) {
        final Counter counter = this.registry.find(name).counter();
        return counter == null ? 0.0 : counter.count();
    }

    private MockHttpServletRequest requestWithCookie(final String cookieName, final String cookieValue) {
        final MockHttpServletRequest req = new MockHttpServletRequest();
        req.setCookies(new jakarta.servlet.http.Cookie(cookieName, cookieValue));
        return req;
    }

    private MockHttpServletRequest requestWithoutCookies() {
        return new MockHttpServletRequest();
    }

    // ----------------------------------------------------------------
    // Happy Path — Cookie 있음 → 추출
    // ----------------------------------------------------------------

    @Nested
    @DisplayName("happy path — Cookie 존재 시 추출")
    class HappyPath {

        @Test
        @DisplayName("REFRESH_TOKEN Cookie 가 있으면 토큰 값을 반환하고 cookieAttemptCounter 를 1 증가시킨다")
        void resolve_returnsCookieToken_whenCookiePresent() {
            // Given
            final MockHttpServletRequest req = requestWithCookie(
                    AuthCookieFactory.REFRESH_COOKIE_NAME, COOKIE_TOKEN);

            // When
            final String result = resolver.resolve(req);

            // Then
            assertThat(result).isEqualTo(COOKIE_TOKEN);
            assertThat(counterValue("auth.cookie_attempt_count")).isEqualTo(1.0);
        }

        @Test
        @DisplayName("연속 2회 Cookie 추출 시 cookieAttemptCounter 가 2 증가한다")
        void resolve_incrementsCounter_onEachCookieExtraction() {
            // Given
            final MockHttpServletRequest req = requestWithCookie(
                    AuthCookieFactory.REFRESH_COOKIE_NAME, COOKIE_TOKEN);

            // When
            resolver.resolve(req);
            resolver.resolve(req);

            // Then
            assertThat(counterValue("auth.cookie_attempt_count")).isEqualTo(2.0);
        }
    }

    // ----------------------------------------------------------------
    // Edge Case — 다른 이름의 Cookie 존재
    // ----------------------------------------------------------------

    @Nested
    @DisplayName("edge case — 다른 이름의 Cookie 존재")
    class EdgeCase {

        @Test
        @DisplayName("REFRESH_TOKEN 이름이 아닌 다른 Cookie 만 있으면 null 을 반환한다")
        void resolve_returnsNull_whenOtherCookiePresent() {
            // Given
            final MockHttpServletRequest req = requestWithCookie("OTHER_COOKIE", "some-value");

            // When
            final String result = resolver.resolve(req);

            // Then
            assertThat(result).isNull();
            assertThat(counterValue("auth.cookie_attempt_count")).isEqualTo(0.0);
        }
    }

    // ----------------------------------------------------------------
    // Negative Case — Cookie 부재 → null
    // ----------------------------------------------------------------

    @Nested
    @DisplayName("negative case — Cookie 부재 시 null 반환")
    class NegativeCase {

        @Test
        @DisplayName("Cookie 가 전혀 없으면 null 을 반환하고 카운터가 증가하지 않는다")
        void resolve_returnsNull_whenNoCookies() {
            // Given
            final MockHttpServletRequest req = requestWithoutCookies();

            // When
            final String result = resolver.resolve(req);

            // Then
            assertThat(result).isNull();
            assertThat(counterValue("auth.cookie_attempt_count")).isEqualTo(0.0);
        }
    }
}
