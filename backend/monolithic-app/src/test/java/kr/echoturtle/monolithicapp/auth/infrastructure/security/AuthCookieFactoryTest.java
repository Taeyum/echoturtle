package kr.echoturtle.monolithicapp.auth.infrastructure.security;

import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link AuthCookieFactory} 단위 테스트.
 *
 * <p>Cookie path 정합성 + 속성 + host-only Domain 정책 + 만료 쿠키 매칭을 검증한다.</p>
 *
 * @since 2026-04-29
 */
@DisplayName("AuthCookieFactory")
class AuthCookieFactoryTest {

    private static final long REFRESH_TTL_SECONDS = 1209600L;
    private static final String TEST_JWT = "eyJhbGciOiJSUzI1NiJ9.dummy.signature";

    private final JwtKeyProperties jwtKeyProperties = new JwtKeyProperties(
            "http://localhost:8080/auth",
            "kid-default",
            null,
            null,
            3600L,
            REFRESH_TTL_SECONDS
    );

    private final AuthCookieFactory factory = new AuthCookieFactory(this.jwtKeyProperties, true);

    @Test
    @DisplayName("buildRefreshCookie path 가 refresh endpoint 와 정확히 일치한다")
    void buildRefreshCookie_pathMatchesEndpoint() {
        final ResponseCookie cookie = this.factory.buildRefreshCookie(TEST_JWT);

        assertThat(cookie.getPath()).isEqualTo("/api/v1/auth/token/refresh");
    }

    @Test
    @DisplayName("buildRefreshCookie 의 보안 속성이 정책에 부합한다")
    void buildRefreshCookie_attributesMatchPolicy() {
        final ResponseCookie cookie = this.factory.buildRefreshCookie(TEST_JWT);

        assertThat(cookie.getName()).isEqualTo("REFRESH_TOKEN");
        assertThat(cookie.getValue()).isEqualTo(TEST_JWT);
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Strict");
        assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofSeconds(REFRESH_TTL_SECONDS));
    }

    @Test
    @DisplayName("buildRefreshCookie 는 Domain 을 지정하지 않아 host-only 정책을 적용한다")
    void buildRefreshCookie_domainUnspecified() {
        final ResponseCookie cookie = this.factory.buildRefreshCookie(TEST_JWT);

        assertThat(cookie.getDomain()).isNull();
    }

    @Test
    @DisplayName("buildExpireRefreshCookie path 가 발급 쿠키 path 와 정확히 일치한다")
    void buildExpireRefreshCookie_pathEqualsBuildPath() {
        final ResponseCookie issued = this.factory.buildRefreshCookie(TEST_JWT);
        final ResponseCookie expired = this.factory.buildExpireRefreshCookie();

        assertThat(expired.getPath()).isEqualTo(issued.getPath());
        assertThat(expired.getName()).isEqualTo(issued.getName());
        assertThat(expired.getDomain()).isNull();
    }

    @Test
    @DisplayName("buildExpireRefreshCookie 는 Max-Age 0 + 빈 값으로 즉시 삭제를 지시한다")
    void buildExpireRefreshCookie_maxAgeZeroAndEmptyValue() {
        final ResponseCookie expired = this.factory.buildExpireRefreshCookie();

        assertThat(expired.getMaxAge()).isEqualTo(Duration.ZERO);
        assertThat(expired.getValue()).isEmpty();
    }
}
