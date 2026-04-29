package kr.echoturtle.monolithicapp.auth.api;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import kr.echoturtle.monolithicapp.auth.api.dto.LogoutRequest;
import kr.echoturtle.monolithicapp.auth.api.dto.TokenRefreshRequest;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link RefreshTokenCookieResolver} 단위 테스트.
 *
 * <p>Cookie 우선 정책, body fallback, 토글 OFF 롤백 경로, 메트릭 카운터 증가를 검증한다.
 * DTO {@code @NotBlank} 제거 후 null 허용 여부도 함께 검증한다.</p>
 *
 * @since 2026-04-29
 */
@DisplayName("RefreshTokenCookieResolver")
class RefreshTokenCookieResolverTest {

    private static final String COOKIE_TOKEN = "cookie-refresh-token";
    private static final String BODY_TOKEN = "body-refresh-token";

    private SimpleMeterRegistry registry;

    @BeforeEach
    void setUp() {
        this.registry = new SimpleMeterRegistry();
    }

    private RefreshTokenCookieResolver resolverWithToggle(final boolean cookieEnabled) {
        return new RefreshTokenCookieResolver(cookieEnabled, this.registry);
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
    // 토글 ON (cookieEnabled = true)
    // ----------------------------------------------------------------

    @Nested
    @DisplayName("토글 ON — Cookie 우선 정책")
    class WhenToggleOn {

        @Test
        @DisplayName("Cookie 만 존재하면 Cookie 값을 반환하고 cookieAttemptCounter 를 1 증가시킨다")
        void resolve_returnsCookieToken_whenOnlyCookiePresent() {
            // Given
            final RefreshTokenCookieResolver resolver = resolverWithToggle(true);
            final MockHttpServletRequest req = requestWithCookie(
                    AuthCookieFactory.REFRESH_COOKIE_NAME, COOKIE_TOKEN);

            // When
            final String result = resolver.resolve(req, null);

            // Then
            assertThat(result).isEqualTo(COOKIE_TOKEN);
            assertThat(counterValue("auth.cookie_attempt_count")).isEqualTo(1.0);
            assertThat(counterValue("auth.refresh_body_attempt_count")).isEqualTo(0.0);
            assertThat(counterValue("auth.both_absent_count")).isEqualTo(0.0);
        }

        @Test
        @DisplayName("Cookie 없고 body 만 있으면 body 값을 반환하고 bodyAttemptCounter 를 1 증가시킨다")
        void resolve_returnsBodyToken_whenOnlyBodyPresent() {
            // Given
            final RefreshTokenCookieResolver resolver = resolverWithToggle(true);
            final MockHttpServletRequest req = requestWithoutCookies();

            // When
            final String result = resolver.resolve(req, BODY_TOKEN);

            // Then
            assertThat(result).isEqualTo(BODY_TOKEN);
            assertThat(counterValue("auth.cookie_attempt_count")).isEqualTo(0.0);
            assertThat(counterValue("auth.refresh_body_attempt_count")).isEqualTo(1.0);
            assertThat(counterValue("auth.both_absent_count")).isEqualTo(0.0);
        }

        @Test
        @DisplayName("Cookie 와 body 둘 다 있으면 Cookie 를 우선 반환하고 cookieAttemptCounter 만 1 증가한다")
        void resolve_prefersCookieOverBody_whenBothPresent() {
            // Given
            final RefreshTokenCookieResolver resolver = resolverWithToggle(true);
            final MockHttpServletRequest req = requestWithCookie(
                    AuthCookieFactory.REFRESH_COOKIE_NAME, COOKIE_TOKEN);

            // When
            final String result = resolver.resolve(req, BODY_TOKEN);

            // Then
            assertThat(result).isEqualTo(COOKIE_TOKEN);
            assertThat(counterValue("auth.cookie_attempt_count")).isEqualTo(1.0);
            assertThat(counterValue("auth.refresh_body_attempt_count")).isEqualTo(0.0);
        }

        @Test
        @DisplayName("Cookie 와 body 둘 다 없으면 null 을 반환하고 bothAbsentCounter 를 1 증가시킨다")
        void resolve_returnsNull_whenBothAbsent() {
            // Given
            final RefreshTokenCookieResolver resolver = resolverWithToggle(true);
            final MockHttpServletRequest req = requestWithoutCookies();

            // When
            final String result = resolver.resolve(req, null);

            // Then
            assertThat(result).isNull();
            assertThat(counterValue("auth.cookie_attempt_count")).isEqualTo(0.0);
            assertThat(counterValue("auth.refresh_body_attempt_count")).isEqualTo(0.0);
            assertThat(counterValue("auth.both_absent_count")).isEqualTo(1.0);
        }
    }

    // ----------------------------------------------------------------
    // 토글 OFF (cookieEnabled = false) — body 단독 롤백 경로
    // ----------------------------------------------------------------

    @Nested
    @DisplayName("토글 OFF — body 단독 롤백 경로")
    class WhenToggleOff {

        @Test
        @DisplayName("Cookie 만 있고 body 없으면 Cookie 를 무시하고 null 을 반환한다")
        void resolve_ignoresCookie_whenToggleDisabled() {
            // Given
            final RefreshTokenCookieResolver resolver = resolverWithToggle(false);
            final MockHttpServletRequest req = requestWithCookie(
                    AuthCookieFactory.REFRESH_COOKIE_NAME, COOKIE_TOKEN);

            // When
            final String result = resolver.resolve(req, null);

            // Then
            assertThat(result).isNull();
            assertThat(counterValue("auth.cookie_attempt_count")).isEqualTo(0.0);
            assertThat(counterValue("auth.both_absent_count")).isEqualTo(1.0);
        }

        @Test
        @DisplayName("body 만 있으면 body 값을 반환하고 bodyAttemptCounter 를 1 증가시킨다")
        void resolve_returnsBody_whenToggleDisabled_andBodyPresent() {
            // Given
            final RefreshTokenCookieResolver resolver = resolverWithToggle(false);
            final MockHttpServletRequest req = requestWithoutCookies();

            // When
            final String result = resolver.resolve(req, BODY_TOKEN);

            // Then
            assertThat(result).isEqualTo(BODY_TOKEN);
            assertThat(counterValue("auth.cookie_attempt_count")).isEqualTo(0.0);
            assertThat(counterValue("auth.refresh_body_attempt_count")).isEqualTo(1.0);
        }
    }

    // ----------------------------------------------------------------
    // DTO null 허용 검증
    // ----------------------------------------------------------------

    @Nested
    @DisplayName("DTO — @NotBlank 제거 후 null 허용")
    class DtoNullAllowed {

        private Validator validator;

        @BeforeEach
        void setUpValidator() {
            this.validator = Validation.buildDefaultValidatorFactory().getValidator();
        }

        @Test
        @DisplayName("TokenRefreshRequest 는 null refreshToken 으로 생성해도 Bean Validation 위반이 없다")
        void tokenRefreshRequest_allowsNullRefreshToken() {
            // Given
            final TokenRefreshRequest request = new TokenRefreshRequest(null);

            // When
            final Set<ConstraintViolation<TokenRefreshRequest>> violations =
                    this.validator.validate(request);

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("LogoutRequest 는 null refreshToken 으로 생성해도 Bean Validation 위반이 없다")
        void logoutRequest_allowsNullRefreshToken() {
            // Given
            final LogoutRequest request = new LogoutRequest(null);

            // When
            final Set<ConstraintViolation<LogoutRequest>> violations =
                    this.validator.validate(request);

            // Then
            assertThat(violations).isEmpty();
        }
    }
}
