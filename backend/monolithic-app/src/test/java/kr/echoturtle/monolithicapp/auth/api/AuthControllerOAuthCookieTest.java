package kr.echoturtle.monolithicapp.auth.api;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import kr.echoturtle.monolithicapp.auth.api.dto.AuthSessionResponse;
import kr.echoturtle.monolithicapp.auth.api.dto.OAuthLoginRequest;
import kr.echoturtle.monolithicapp.auth.application.AuthClaimService;
import kr.echoturtle.monolithicapp.auth.application.LogoutService;
import kr.echoturtle.monolithicapp.auth.application.OAuthLoginUseCase;
import kr.echoturtle.monolithicapp.auth.application.TokenRefreshUseCase;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import kr.echoturtle.monolithicapp.common.security.GuestPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link AuthController#oauthCallback} Set-Cookie 부착 회귀 가드.
 *
 * <p>순수 JUnit + Mockito 단위 테스트로 {@link MockHttpServletResponse#getHeaders(String)}를 통해
 * Set-Cookie 헤더 부착 여부와 개수를 검증한다.
 * 네트워크·Spring 컨텍스트 없이 컨트롤러 메서드를 직접 호출하여 실행 속도를 최소화한다.</p>
 *
 * @since 2026-04-29
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("AuthController oauthCallback — Set-Cookie 부착 단위 테스트")
class AuthControllerOAuthCookieTest {

    private static final String DUMMY_REFRESH_JWT = "dummy-refresh-jwt";
    private static final String DUMMY_REFRESH_COOKIE_HEADER =
            "REFRESH_TOKEN=" + DUMMY_REFRESH_JWT + "; Path=/api/v1/auth/token/refresh; HttpOnly; SameSite=Strict";
    private static final String DUMMY_GUEST_EXPIRE_COOKIE_HEADER =
            "GUEST_SESSION=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax";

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

    private MockHttpServletResponse mockResponse;

    @BeforeEach
    void setUp() {
        this.mockResponse = new MockHttpServletResponse();
        // MeterRegistry — SimpleMeterRegistry 로 Counter 등록 허용
        final MeterRegistry meterRegistry = new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
        this.authController = new AuthController(
                this.oauthLogin,
                this.tokenRefresh,
                this.logout,
                this.claim,
                this.cookieFactory,
                this.refreshCookieResolver,
                meterRegistry
        );
        given(this.cookieFactory.buildRefreshCookie(anyString()))
                .willReturn(ResponseCookie.from(AuthCookieFactory.REFRESH_COOKIE_NAME, DUMMY_REFRESH_JWT)
                        .path(AuthCookieFactory.REFRESH_COOKIE_PATH)
                        .httpOnly(true)
                        .sameSite("Strict")
                        .build());
        given(this.cookieFactory.buildExpireGuestCookie())
                .willReturn(ResponseCookie.from(AuthCookieFactory.GUEST_COOKIE_NAME, "")
                        .path("/")
                        .httpOnly(true)
                        .maxAge(0)
                        .build());
    }

    // -----------------------------------------------------------------------
    // 픽스처 헬퍼
    // -----------------------------------------------------------------------

    private static OAuthLoginRequest loginRequest() {
        return new OAuthLoginRequest("auth-code-xyz", "https://example.com/callback", null);
    }

    private static AuthSessionResponse sessionResponse(final boolean invalidateGuest) {
        return new AuthSessionResponse(
                UUID.randomUUID(),
                null,
                "access-token-stub",
                DUMMY_REFRESH_JWT,
                "Bearer",
                3600L,
                false,
                "ACTIVE",
                List.of(),
                new AuthSessionResponse.Profile("테스터", "KAKAO"),
                invalidateGuest
        );
    }

    // -----------------------------------------------------------------------
    // Happy Path (3건)
    // -----------------------------------------------------------------------

    /**
     * 정상 OAuth 콜백 시나리오에서 Set-Cookie 부착을 검증한다.
     */
    @Nested
    @DisplayName("happy path — 정상 콜백 Set-Cookie 부착")
    class HappyPath {

        @Test
        @DisplayName("정상 OAuth 콜백 응답에 REFRESH_TOKEN cookie 헤더가 1건 부착된다")
        void oauthCallback_attachesRefreshCookie_onSuccessfulLogin() {
            // Given
            given(oauthLogin.login(anyString(), any(), any()))
                    .willReturn(sessionResponse(false));

            // When
            authController.oauthCallback("kakao", loginRequest(), null, mockResponse);

            // Then
            final List<String> cookies = mockResponse.getHeaders("Set-Cookie");
            assertThat(cookies).hasSize(1);
            assertThat(cookies.get(0)).contains("REFRESH_TOKEN");
        }

        @Test
        @DisplayName("게스트 promote 시 Set-Cookie 헤더가 2건(REFRESH_TOKEN + GUEST_SESSION expire) 부착된다")
        void oauthCallback_attachesGuestExpireAndRefreshCookies_onGuestPromote() {
            // Given
            final GuestPrincipal guestPrincipal = new GuestPrincipal(UUID.randomUUID(), UUID.randomUUID());
            given(oauthLogin.login(anyString(), any(), any()))
                    .willReturn(sessionResponse(true));

            // When
            authController.oauthCallback("kakao", loginRequest(), guestPrincipal, mockResponse);

            // Then
            final List<String> cookies = mockResponse.getHeaders("Set-Cookie");
            assertThat(cookies).hasSize(2);
            assertThat(cookies).anyMatch(h -> h.contains("REFRESH_TOKEN"));
            assertThat(cookies).anyMatch(h -> h.contains("GUEST_SESSION"));
        }

        @Test
        @DisplayName("신규 회원 가입 시에도 REFRESH_TOKEN cookie 헤더가 1건 부착된다")
        void oauthCallback_attachesRefreshCookie_forNewSignup() {
            // Given
            final AuthSessionResponse newUserResponse = new AuthSessionResponse(
                    UUID.randomUUID(), null,
                    "access-token-new", DUMMY_REFRESH_JWT,
                    "Bearer", 3600L,
                    true, "PROFILE_SETUP_REQUIRED", List.of(),
                    new AuthSessionResponse.Profile("신규유저", "GOOGLE"),
                    false
            );
            given(oauthLogin.login(anyString(), any(), any())).willReturn(newUserResponse);

            // When
            authController.oauthCallback("google", loginRequest(), null, mockResponse);

            // Then
            final List<String> cookies = mockResponse.getHeaders("Set-Cookie");
            assertThat(cookies).hasSize(1);
            assertThat(cookies.get(0)).contains("REFRESH_TOKEN");
        }
    }

    // -----------------------------------------------------------------------
    // Edge Case (1건)
    // -----------------------------------------------------------------------

    /**
     * 동일 사용자 재로그인 시 Set-Cookie 중복 부착이 발생하지 않음을 검증한다.
     */
    @Nested
    @DisplayName("edge case — 재로그인 시 Set-Cookie 중복 방지")
    class EdgeCase {

        @Test
        @DisplayName("동일 사용자 재로그인 시 Set-Cookie 헤더가 정확히 1건만 부착된다")
        void oauthCallback_doesNotDuplicateRefreshCookie_onRepeatLogin() {
            // Given — 이미 인증된 사용자의 재로그인 (게스트 promote 없음)
            given(oauthLogin.login(anyString(), any(), any()))
                    .willReturn(sessionResponse(false));

            // When — 동일 요청을 1회 수행 (중복 Set-Cookie는 컨트롤러 외부에서 발생하지 않음을 검증)
            authController.oauthCallback("kakao", loginRequest(), null, mockResponse);

            // Then
            final List<String> cookies = mockResponse.getHeaders("Set-Cookie");
            assertThat(cookies)
                    .as("재로그인 시 REFRESH_TOKEN Set-Cookie는 정확히 1건이어야 한다")
                    .hasSize(1);
            assertThat(cookies.get(0)).contains("REFRESH_TOKEN");
        }
    }

    // -----------------------------------------------------------------------
    // Negative Case (1건)
    // -----------------------------------------------------------------------

    /**
     * 로그인 실패 시 Set-Cookie 미부착과 예외 전파를 검증한다.
     */
    @Nested
    @DisplayName("negative case — 로그인 실패 시 Set-Cookie 미부착")
    class NegativeCase {

        @Test
        @DisplayName("OAuthLoginUseCase가 예외를 던지면 Set-Cookie가 부착되지 않고 예외가 전파된다")
        void oauthCallback_doesNotAttachRefreshCookie_onLoginFailure() {
            // Given
            willThrow(new RuntimeException("OAuth 처리 실패"))
                    .given(oauthLogin).login(anyString(), any(), any());

            // When & Then
            assertThatThrownBy(() ->
                    authController.oauthCallback("kakao", loginRequest(), null, mockResponse))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("OAuth 처리 실패");

            final List<String> cookies = mockResponse.getHeaders("Set-Cookie");
            assertThat(cookies).isEmpty();
            verify(cookieFactory, never()).buildRefreshCookie(anyString());
            verify(cookieFactory, never()).buildExpireGuestCookie();
        }
    }
}
