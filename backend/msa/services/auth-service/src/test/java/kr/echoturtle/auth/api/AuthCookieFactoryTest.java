package kr.echoturtle.auth.api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AuthCookieFactory 단위 테스트.
 *
 * <p>C-4: AUTH_SESSION HttpOnly 쿠키 발급 contract 검증.</p>
 */
class AuthCookieFactoryTest {

    private final AuthCookieFactory factory = new AuthCookieFactory(3600L, 1209600L, false);

    // ── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path: AUTH_SESSION 쿠키 발급")
    class HappyPath {

        @Test
        @DisplayName("buildAuthSessionCookie 는 AUTH_SESSION 이름으로 쿠키를 생성한다")
        void buildAuthSessionCookie_nameIsAuthSession() {
            final ResponseCookie cookie = factory.buildAuthSessionCookie("jwt-value");
            assertThat(cookie.getName()).isEqualTo("AUTH_SESSION");
        }

        @Test
        @DisplayName("AUTH_SESSION 쿠키는 HttpOnly 속성을 가진다")
        void buildAuthSessionCookie_isHttpOnly() {
            final ResponseCookie cookie = factory.buildAuthSessionCookie("jwt-value");
            assertThat(cookie.isHttpOnly()).isTrue();
        }

        @Test
        @DisplayName("AUTH_SESSION 쿠키의 Path 는 / 이다")
        void buildAuthSessionCookie_pathIsRoot() {
            final ResponseCookie cookie = factory.buildAuthSessionCookie("jwt-value");
            assertThat(cookie.getPath()).isEqualTo("/");
        }

        @Test
        @DisplayName("AUTH_SESSION 쿠키의 SameSite 는 Lax 이다")
        void buildAuthSessionCookie_sameSiteIsLax() {
            final ResponseCookie cookie = factory.buildAuthSessionCookie("jwt-value");
            assertThat(cookie.getSameSite()).isEqualTo("Lax");
        }

        @Test
        @DisplayName("AUTH_SESSION 쿠키의 Max-Age 는 accessTtlSeconds 와 동일하다")
        void buildAuthSessionCookie_maxAgeEqualsAccessTtl() {
            final ResponseCookie cookie = factory.buildAuthSessionCookie("jwt-value");
            assertThat(cookie.getMaxAge().getSeconds()).isEqualTo(3600L);
        }
    }

    // ── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case: 만료 쿠키")
    class EdgeCase {

        @Test
        @DisplayName("buildExpireAuthSessionCookie 는 Max-Age=0 쿠키를 생성한다")
        void buildExpireAuthSessionCookie_maxAgeIsZero() {
            final ResponseCookie cookie = factory.buildExpireAuthSessionCookie();
            assertThat(cookie.getMaxAge().getSeconds()).isEqualTo(0);
        }

        @Test
        @DisplayName("buildExpireAuthSessionCookie 는 AUTH_SESSION 이름으로 생성된다")
        void buildExpireAuthSessionCookie_nameIsAuthSession() {
            final ResponseCookie cookie = factory.buildExpireAuthSessionCookie();
            assertThat(cookie.getName()).isEqualTo("AUTH_SESSION");
        }
    }

    // ── Negative Test (30%) ──────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Test: REFRESH_TOKEN 쿠키와 구분")
    class NegativeTest {

        @Test
        @DisplayName("buildRefreshCookie 는 REFRESH_TOKEN 이름으로 생성된다")
        void buildRefreshCookie_nameIsRefreshToken() {
            final ResponseCookie cookie = factory.buildRefreshCookie("refresh-jwt");
            assertThat(cookie.getName()).isEqualTo("REFRESH_TOKEN");
        }

        @Test
        @DisplayName("REFRESH_TOKEN 쿠키는 AUTH_SESSION 과 다른 path 를 가진다")
        void refreshCookie_differentPathFromAuthSession() {
            final ResponseCookie authSession = factory.buildAuthSessionCookie("jwt");
            final ResponseCookie refresh = factory.buildRefreshCookie("refresh-jwt");
            assertThat(refresh.getPath()).isNotEqualTo(authSession.getPath());
        }
    }
}
