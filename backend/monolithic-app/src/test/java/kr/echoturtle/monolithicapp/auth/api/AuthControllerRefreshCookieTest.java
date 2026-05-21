package kr.echoturtle.monolithicapp.auth.api;

import kr.echoturtle.monolithicapp.auth.api.dto.TokenRefreshResponse;
import kr.echoturtle.monolithicapp.auth.application.AuthClaimService;
import kr.echoturtle.monolithicapp.auth.application.LogoutService;
import kr.echoturtle.monolithicapp.auth.application.OAuthLoginUseCase;
import kr.echoturtle.monolithicapp.auth.application.TokenRefreshUseCase;
import kr.echoturtle.monolithicapp.auth.application.dto.TokenRefreshResult;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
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
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link AuthController#refresh} Set-Cookie 부착 및 Cookie 단독 채널 단위 테스트.
 *
 * <p>순수 JUnit + Mockito 단위 테스트로 {@link MockHttpServletResponse#getHeaders(String)}를 통해
 * Set-Cookie 헤더 부착 여부와 내용을 검증한다.
 * body 파라미터 제거 후 Cookie 단독 채널로 동작하는 형상을 검증한다.</p>
 *
 * @since 2026-04-29
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("AuthController refresh — Cookie 단독 채널 Set-Cookie 단위 테스트")
class AuthControllerRefreshCookieTest {

    private static final String COOKIE_TOKEN = "cookie-refresh-token-stub";
    private static final String NEW_REFRESH_TOKEN = "new-rotated-refresh-token-stub";
    private static final String NEW_ACCESS_TOKEN = "new-access-token-stub";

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

    private MockHttpServletRequest mockRequest;
    private MockHttpServletResponse mockResponse;

    @BeforeEach
    void setUp() {
        this.authController = new AuthController(
                this.oauthLogin,
                this.tokenRefresh,
                this.logout,
                this.claim,
                this.cookieFactory,
                this.refreshCookieResolver);
        this.mockRequest = new MockHttpServletRequest();
        this.mockResponse = new MockHttpServletResponse();
        given(this.cookieFactory.buildRefreshCookie(anyString()))
                .willReturn(ResponseCookie.from(AuthCookieFactory.REFRESH_COOKIE_NAME, NEW_REFRESH_TOKEN)
                        .path(AuthCookieFactory.REFRESH_COOKIE_PATH)
                        .httpOnly(true)
                        .sameSite("Strict")
                        .build());
    }

    // -----------------------------------------------------------------------
    // 픽스처 헬퍼
    // -----------------------------------------------------------------------

    private static TokenRefreshResult stubRefreshResult() {
        final TokenRefreshResponse response = new TokenRefreshResponse(
                NEW_ACCESS_TOKEN, "Bearer", 3600L);
        return new TokenRefreshResult(response, NEW_REFRESH_TOKEN);
    }

    // -----------------------------------------------------------------------
    // Happy Path (2건)
    // -----------------------------------------------------------------------

    /**
     * Cookie 단독 채널 정상 Refresh Token Rotation 시나리오를 검증한다.
     */
    @Nested
    @DisplayName("happy path — Cookie 단독 정상 회전")
    class HappyPath {

        @Test
        @DisplayName("Cookie 에 REFRESH_TOKEN 이 있으면 정상 회전 후 Set-Cookie 가 부착된다")
        void refresh_setsCookieFromCookieChannel() {
            // Given
            given(refreshCookieResolver.resolve(any())).willReturn(COOKIE_TOKEN);
            given(tokenRefresh.refresh(COOKIE_TOKEN)).willReturn(stubRefreshResult());

            // When
            authController.refresh(mockRequest, mockResponse);

            // Then
            final List<String> cookies = mockResponse.getHeaders("Set-Cookie");
            assertThat(cookies).hasSize(1);
            assertThat(cookies.get(0)).contains(AuthCookieFactory.REFRESH_COOKIE_NAME);
        }

        @Test
        @DisplayName("정상 회전 시 TokenRefreshUseCase 가 Cookie 에서 추출한 토큰으로 호출된다")
        void refresh_callsUseCaseWithCookieToken() {
            // Given
            given(refreshCookieResolver.resolve(any())).willReturn(COOKIE_TOKEN);
            given(tokenRefresh.refresh(COOKIE_TOKEN)).willReturn(stubRefreshResult());

            // When
            authController.refresh(mockRequest, mockResponse);

            // Then
            verify(tokenRefresh).refresh(COOKIE_TOKEN);
        }
    }

    // -----------------------------------------------------------------------
    // Edge Case (1건)
    // -----------------------------------------------------------------------

    /**
     * 응답 body 에 accessToken 키 존재 + refreshToken 키 부재를 검증한다.
     */
    @Nested
    @DisplayName("edge case — 응답 body accessToken 존재 + refreshToken 키 부재")
    class EdgeCase {

        @Test
        @DisplayName("refresh 응답 body 에 accessToken 이 존재하고 refreshToken 필드가 없다")
        void refresh_responseBody_hasAccessToken_noRefreshToken() {
            // Given
            given(refreshCookieResolver.resolve(any())).willReturn(COOKIE_TOKEN);
            given(tokenRefresh.refresh(COOKIE_TOKEN)).willReturn(stubRefreshResult());

            // When
            final var result = authController.refresh(mockRequest, mockResponse);

            // Then — AccessToken 은 ADR-1 출구 형상에 따라 body 유지
            assertThat(result.getBody()).isNotNull();
            assertThat(result.getBody().accessToken()).isEqualTo(NEW_ACCESS_TOKEN);
            // refreshToken 필드가 record 에 존재하지 않으므로 컴파일 타임 보장
            // (tokenRefreshResponse.refreshToken() 호출 시 컴파일 에러 발생)
        }
    }

    // -----------------------------------------------------------------------
    // Negative Case (3건)
    // -----------------------------------------------------------------------

    /**
     * Cookie 부재 또는 UseCase 예외 발생 시 컨트롤러 동작을 검증한다.
     */
    @Nested
    @DisplayName("negative case — Cookie 부재 및 UseCase 예외 전파")
    class NegativeCase {

        @Test
        @DisplayName("Cookie 부재 시 BusinessException(REFRESH_TOKEN_FORMAT) 이 던져진다")
        void refresh_throwsBusinessException_whenCookieAbsent() {
            // Given
            given(refreshCookieResolver.resolve(any())).willReturn(null);

            // When & Then
            assertThatThrownBy(() ->
                    authController.refresh(mockRequest, mockResponse))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.REFRESH_TOKEN_FORMAT);
                    });

            assertThat(mockResponse.getHeaders("Set-Cookie")).isEmpty();
            verify(tokenRefresh, never()).refresh(anyString());
        }

        @Test
        @DisplayName("UseCase 가 REFRESH_TOKEN_REUSE 예외를 던지면 컨트롤러를 통과하여 전파된다")
        void refresh_propagatesReuseException_fromUseCase() {
            // Given
            given(refreshCookieResolver.resolve(any())).willReturn(COOKIE_TOKEN);
            willThrow(new BusinessException(AuthErrorCode.REFRESH_TOKEN_REUSE))
                    .given(tokenRefresh).refresh(COOKIE_TOKEN);

            // When & Then
            assertThatThrownBy(() ->
                    authController.refresh(mockRequest, mockResponse))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.REFRESH_TOKEN_REUSE);
                    });

            assertThat(mockResponse.getHeaders("Set-Cookie")).isEmpty();
        }

        @Test
        @DisplayName("UseCase 가 REFRESH_TOKEN_EXPIRED 예외를 던지면 컨트롤러를 통과하여 전파된다")
        void refresh_propagatesExpiredException_fromUseCase() {
            // Given
            given(refreshCookieResolver.resolve(any())).willReturn(COOKIE_TOKEN);
            willThrow(new BusinessException(AuthErrorCode.REFRESH_TOKEN_EXPIRED))
                    .given(tokenRefresh).refresh(COOKIE_TOKEN);

            // When & Then
            assertThatThrownBy(() ->
                    authController.refresh(mockRequest, mockResponse))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.REFRESH_TOKEN_EXPIRED);
                    });
        }
    }

    // -----------------------------------------------------------------------
    // 회귀 가드 (1건)
    // -----------------------------------------------------------------------

    /**
     * AuthErrorCode 변경 후 code 값이 계약대로 유지되는지 검증한다.
     */
    @Nested
    @DisplayName("회귀 가드 — AuthErrorCode.REFRESH_TOKEN_REUSE code 값 고정")
    class RegressionGuard {

        @Test
        @DisplayName("AuthErrorCode.REFRESH_TOKEN_REUSE.code() 가 AUTH_REFRESH_REUSE_DETECTED 이다")
        void errorCode_REFRESH_TOKEN_REUSE_hasCorrectCode() {
            assertThat(AuthErrorCode.REFRESH_TOKEN_REUSE.code()).isEqualTo("AUTH_REFRESH_REUSE_DETECTED");
        }
    }
}
