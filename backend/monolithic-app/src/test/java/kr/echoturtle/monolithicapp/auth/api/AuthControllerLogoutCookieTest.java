package kr.echoturtle.monolithicapp.auth.api;

import jakarta.servlet.http.Cookie;
import kr.echoturtle.monolithicapp.auth.application.AuthClaimService;
import kr.echoturtle.monolithicapp.auth.application.LogoutService;
import kr.echoturtle.monolithicapp.auth.application.OAuthLoginUseCase;
import kr.echoturtle.monolithicapp.auth.application.TokenRefreshUseCase;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link AuthController#logoutCanonical} Set-Cookie 부착 단위 테스트.
 *
 * <p>순수 JUnit + Mockito 단위 테스트로 네트워크·Spring 컨텍스트 없이 컨트롤러 메서드를 직접 호출한다.
 * legacy {@code DELETE /sessions/current} 핸들러 제거 후 canonical 엔드포인트 단독 시나리오를 검증한다.</p>
 *
 * @since 2026-04-29
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("AuthController Logout — canonical Set-Cookie 부착 + idempotent 단위 테스트")
class AuthControllerLogoutCookieTest {

    private static final String VALID_REFRESH_JWT = "valid-refresh-jwt-token";

    @Mock
    private OAuthLoginUseCase oauthLogin;

    @Mock
    private TokenRefreshUseCase tokenRefresh;

    @Mock
    private LogoutService logout;

    @Mock
    private AuthClaimService claim;

    @Mock
    private AuthCookieFactory cookieFactory;

    @Mock
    private RefreshTokenCookieResolver refreshCookieResolver;

    private AuthController authController;

    @BeforeEach
    void setUp() {
        this.authController = new AuthController(
                this.oauthLogin,
                this.tokenRefresh,
                this.logout,
                this.claim,
                this.cookieFactory,
                this.refreshCookieResolver
        );
        given(this.cookieFactory.buildExpireRefreshCookie())
                .willReturn(ResponseCookie.from(AuthCookieFactory.REFRESH_COOKIE_NAME, "")
                        .path(AuthCookieFactory.REFRESH_COOKIE_PATH)
                        .httpOnly(true)
                        .maxAge(0)
                        .sameSite("Strict")
                        .build());
    }

    // -----------------------------------------------------------------------
    // 픽스처 헬퍼
    // -----------------------------------------------------------------------

    private static MockHttpServletRequest requestWithRefreshCookie() {
        final MockHttpServletRequest req = new MockHttpServletRequest();
        req.setCookies(new Cookie(AuthCookieFactory.REFRESH_COOKIE_NAME, VALID_REFRESH_JWT));
        return req;
    }

    private static MockHttpServletRequest requestWithoutCookie() {
        return new MockHttpServletRequest();
    }

    // -----------------------------------------------------------------------
    // Happy (2건)
    // -----------------------------------------------------------------------

    /**
     * canonical 엔드포인트 정상 시나리오를 검증한다.
     */
    @Nested
    @DisplayName("happy — 정상 로그아웃")
    class Happy {

        @Test
        @DisplayName("Cookie 존재 시 LogoutService.logout 호출 + Set-Cookie 만료 부착 + 204 반환")
        void logoutCanonical_invalidatesFamily_whenCookiePresent() {
            // Given
            given(refreshCookieResolver.resolve(ArgumentMatchers.any()))
                    .willReturn(VALID_REFRESH_JWT);
            final MockHttpServletResponse response = new MockHttpServletResponse();

            // When
            final var result = authController.logoutCanonical(requestWithRefreshCookie(), response);

            // Then
            assertThat(result.getStatusCode().value()).isEqualTo(204);
            verify(logout).logout(VALID_REFRESH_JWT);
            final List<String> setCookies = response.getHeaders("Set-Cookie");
            assertThat(setCookies).hasSize(1);
            assertThat(setCookies.get(0)).contains("REFRESH_TOKEN").contains("Max-Age=0");
        }

        @Test
        @DisplayName("다중 device 시나리오 — 각 family 독립 invalidation 2회 수행")
        void logoutCanonical_invalidatesEachFamilyIndependently_onMultiDevice() {
            // Given
            final String device1Token = "device1-refresh-jwt";
            final String device2Token = "device2-refresh-jwt";
            given(refreshCookieResolver.resolve(ArgumentMatchers.any()))
                    .willReturn(device1Token)
                    .willReturn(device2Token);
            final MockHttpServletResponse response1 = new MockHttpServletResponse();
            final MockHttpServletResponse response2 = new MockHttpServletResponse();

            // When
            authController.logoutCanonical(requestWithRefreshCookie(), response1);
            authController.logoutCanonical(requestWithRefreshCookie(), response2);

            // Then
            verify(logout).logout(device1Token);
            verify(logout).logout(device2Token);
            assertThat(response1.getHeaders("Set-Cookie")).hasSize(1);
            assertThat(response2.getHeaders("Set-Cookie")).hasSize(1);
        }
    }

    // -----------------------------------------------------------------------
    // Edge (2건)
    // -----------------------------------------------------------------------

    /**
     * canonical 엔드포인트 경계 시나리오를 검증한다.
     */
    @Nested
    @DisplayName("edge — 경계 케이스")
    class Edge {

        @Test
        @DisplayName("Cookie 부재 시 LogoutService 미호출 + 204 (idempotent)")
        void logoutCanonical_returns204_whenCookieAbsent() {
            // Given
            given(refreshCookieResolver.resolve(ArgumentMatchers.any()))
                    .willReturn(null);
            final MockHttpServletResponse response = new MockHttpServletResponse();

            // When
            final var result = authController.logoutCanonical(requestWithoutCookie(), response);

            // Then
            assertThat(result.getStatusCode().value()).isEqualTo(204);
            verify(logout, never()).logout(ArgumentMatchers.anyString());
        }

        @Test
        @DisplayName("만료 JWT — BusinessException 전파 + Set-Cookie 만료 부착")
        void logoutCanonical_propagatesExpiredException_andAttachesExpireCookie() {
            // Given
            given(refreshCookieResolver.resolve(ArgumentMatchers.any()))
                    .willReturn(VALID_REFRESH_JWT);
            final BusinessException expiredException = new BusinessException(StubErrorCode.EXPIRED_REFRESH_TOKEN);
            willThrow(expiredException).given(logout).logout(VALID_REFRESH_JWT);
            final MockHttpServletResponse response = new MockHttpServletResponse();

            // When & Then
            assertThatThrownBy(() -> authController.logoutCanonical(requestWithRefreshCookie(), response))
                    .isSameAs(expiredException);
            final List<String> setCookies = response.getHeaders("Set-Cookie");
            assertThat(setCookies).hasSize(1);
            assertThat(setCookies.get(0)).contains("REFRESH_TOKEN").contains("Max-Age=0");
        }
    }

    // -----------------------------------------------------------------------
    // Negative (1건)
    // -----------------------------------------------------------------------

    /**
     * canonical 엔드포인트 실패 시나리오를 검증한다.
     */
    @Nested
    @DisplayName("negative — 변조 JWT 처리")
    class Negative {

        @Test
        @DisplayName("변조 JWT — BusinessException + Set-Cookie 만료 부착 + family revoke 미수행")
        void logoutCanonical_attachesExpireCookie_butDoesNotInvalidateFamily_onTamperedJwt() {
            // Given
            final String tamperedJwt = "tampered.jwt.token";
            given(refreshCookieResolver.resolve(ArgumentMatchers.any()))
                    .willReturn(tamperedJwt);
            final BusinessException tamperedEx = new BusinessException(StubErrorCode.INVALID_REFRESH_TOKEN);
            willThrow(tamperedEx).given(logout).logout(tamperedJwt);
            final MockHttpServletResponse response = new MockHttpServletResponse();

            // When & Then
            assertThatThrownBy(() -> authController.logoutCanonical(requestWithRefreshCookie(), response))
                    .isSameAs(tamperedEx);
            verify(logout, times(1)).logout(tamperedJwt);
            final List<String> setCookies = response.getHeaders("Set-Cookie");
            assertThat(setCookies).hasSize(1)
                    .first().asString().contains("REFRESH_TOKEN").contains("Max-Age=0");
        }
    }

    // -----------------------------------------------------------------------
    // 내부 스텁 ErrorCode
    // -----------------------------------------------------------------------

    /**
     * 테스트 전용 ErrorCode 스텁 — 실제 AuthErrorCode 변경 금지 정책 준수.
     */
    private enum StubErrorCode implements ErrorCode {

        EXPIRED_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "RT-401", "Refresh Token 이 만료되었습니다"),
        INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "RT-402", "Refresh Token 서명이 유효하지 않습니다");

        private final HttpStatus httpStatus;
        private final String code;
        private final String message;

        StubErrorCode(final HttpStatus httpStatus, final String code, final String message) {
            this.httpStatus = httpStatus;
            this.code = code;
            this.message = message;
        }

        @Override
        public HttpStatus status() {
            return this.httpStatus;
        }

        @Override
        public String code() {
            return this.code;
        }

        @Override
        public String message() {
            return this.message;
        }
    }
}
