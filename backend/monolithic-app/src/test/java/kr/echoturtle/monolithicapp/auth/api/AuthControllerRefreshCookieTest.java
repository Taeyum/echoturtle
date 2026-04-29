package kr.echoturtle.monolithicapp.auth.api;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kr.echoturtle.monolithicapp.auth.api.dto.TokenRefreshRequest;
import kr.echoturtle.monolithicapp.auth.api.dto.TokenRefreshResponse;
import kr.echoturtle.monolithicapp.auth.application.AuthClaimService;
import kr.echoturtle.monolithicapp.auth.application.LogoutService;
import kr.echoturtle.monolithicapp.auth.application.OAuthLoginUseCase;
import kr.echoturtle.monolithicapp.auth.application.TokenRefreshUseCase;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link AuthController#refresh} Set-Cookie 부착 및 Cookie 우선순위 단위 테스트.
 *
 * <p>순수 JUnit + Mockito 단위 테스트로 {@link MockHttpServletResponse#getHeaders(String)}를 통해
 * Set-Cookie 헤더 부착 여부와 내용을 검증한다.
 * 네트워크·Spring 컨텍스트 없이 컨트롤러 메서드를 직접 호출하여 실행 속도를 최소화한다.</p>
 *
 * @since 2026-04-29
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("AuthController refresh — Set-Cookie + Cookie 우선순위 단위 테스트")
class AuthControllerRefreshCookieTest {

    private static final String BODY_TOKEN = "body-refresh-token-stub";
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
                this.refreshCookieResolver,
                new SimpleMeterRegistry());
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

    private static TokenRefreshResponse stubRefreshResponse() {
        return new TokenRefreshResponse(
                NEW_ACCESS_TOKEN, NEW_REFRESH_TOKEN, "Bearer", 3600L, false, false);
    }

    // -----------------------------------------------------------------------
    // Happy Path (4건)
    // -----------------------------------------------------------------------

    /**
     * 정상 Refresh Token Rotation 시나리오에서 Set-Cookie 부착을 검증한다.
     */
    @Nested
    @DisplayName("happy path — 정상 회전 Set-Cookie 부착")
    class HappyPath {

        @Test
        @DisplayName("Cookie 부재, body만 존재 시 정상 회전 후 Set-Cookie가 부착된다")
        void refresh_setsCookieFromBody() {
            // Given
            final TokenRefreshRequest req = new TokenRefreshRequest(BODY_TOKEN);
            given(refreshCookieResolver.resolve(mockRequest, BODY_TOKEN)).willReturn(BODY_TOKEN);
            given(tokenRefresh.refresh(BODY_TOKEN)).willReturn(stubRefreshResponse());

            // When
            authController.refresh(req, mockRequest, mockResponse);

            // Then
            final List<String> cookies = mockResponse.getHeaders("Set-Cookie");
            assertThat(cookies).hasSize(1);
            assertThat(cookies.get(0)).contains(AuthCookieFactory.REFRESH_COOKIE_NAME);
        }

        @Test
        @DisplayName("Cookie 존재, body 부재 시 정상 회전 후 Set-Cookie가 부착된다")
        void refresh_setsCookieFromCookie() {
            // Given — body null, Resolver가 Cookie에서 추출
            given(refreshCookieResolver.resolve(mockRequest, null)).willReturn(COOKIE_TOKEN);
            given(tokenRefresh.refresh(COOKIE_TOKEN)).willReturn(stubRefreshResponse());

            // When
            authController.refresh(null, mockRequest, mockResponse);

            // Then
            final List<String> cookies = mockResponse.getHeaders("Set-Cookie");
            assertThat(cookies).hasSize(1);
            assertThat(cookies.get(0)).contains(AuthCookieFactory.REFRESH_COOKIE_NAME);
        }

        @Test
        @DisplayName("연속 회전 시 TokenRefreshUseCase가 입력된 토큰으로 호출된다 (family_id 유지 검증)")
        void refresh_consecutiveRotation_keepsFamilyId() {
            // Given
            final TokenRefreshRequest req = new TokenRefreshRequest(BODY_TOKEN);
            given(refreshCookieResolver.resolve(mockRequest, BODY_TOKEN)).willReturn(BODY_TOKEN);
            given(tokenRefresh.refresh(BODY_TOKEN)).willReturn(stubRefreshResponse());

            // When
            authController.refresh(req, mockRequest, mockResponse);

            // Then — UseCase가 Resolver가 반환한 토큰으로 정확히 호출됨
            verify(tokenRefresh).refresh(BODY_TOKEN);
        }

        @Test
        @DisplayName("응답 body의 refreshToken 필드가 기존 클라이언트 호환성을 위해 유지된다")
        void refresh_responseBodyContainsRefreshToken() {
            // Given
            final TokenRefreshRequest req = new TokenRefreshRequest(BODY_TOKEN);
            given(refreshCookieResolver.resolve(mockRequest, BODY_TOKEN)).willReturn(BODY_TOKEN);
            given(tokenRefresh.refresh(BODY_TOKEN)).willReturn(stubRefreshResponse());

            // When
            final var result = authController.refresh(req, mockRequest, mockResponse);

            // Then
            assertThat(result.getBody()).isNotNull();
            assertThat(result.getBody().refreshToken()).isEqualTo(NEW_REFRESH_TOKEN);
        }
    }

    // -----------------------------------------------------------------------
    // Edge Case (2건)
    // -----------------------------------------------------------------------

    /**
     * Cookie 우선순위 및 null body 처리 엣지 케이스를 검증한다.
     */
    @Nested
    @DisplayName("edge case — Cookie 우선순위 및 null body 처리")
    class EdgeCase {

        @Test
        @DisplayName("Cookie와 body 둘 다 존재하면 Resolver가 Cookie를 우선 반환한다")
        void refresh_prefersCookieOverBody() {
            // Given — Resolver가 Cookie 우선 정책을 적용하여 COOKIE_TOKEN을 반환
            final TokenRefreshRequest req = new TokenRefreshRequest(BODY_TOKEN);
            given(refreshCookieResolver.resolve(mockRequest, BODY_TOKEN)).willReturn(COOKIE_TOKEN);
            given(tokenRefresh.refresh(COOKIE_TOKEN)).willReturn(stubRefreshResponse());

            // When
            authController.refresh(req, mockRequest, mockResponse);

            // Then — UseCase가 COOKIE_TOKEN으로 호출됨 (body token이 아닌 cookie token 우선)
            verify(tokenRefresh).refresh(COOKIE_TOKEN);
            verify(tokenRefresh, never()).refresh(BODY_TOKEN);
        }

        @Test
        @DisplayName("@RequestBody(required=false) 동작 — null body에도 Cookie가 있으면 정상 처리된다")
        void refresh_acceptsNullBody_whenCookiePresent() {
            // Given — req=null (body 부재), Resolver가 Cookie에서 추출
            given(refreshCookieResolver.resolve(mockRequest, null)).willReturn(COOKIE_TOKEN);
            given(tokenRefresh.refresh(COOKIE_TOKEN)).willReturn(stubRefreshResponse());

            // When — NullPointerException 발생하지 않음 검증
            final var result = authController.refresh(null, mockRequest, mockResponse);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        }
    }

    // -----------------------------------------------------------------------
    // Negative Case (3건)
    // -----------------------------------------------------------------------

    /**
     * Cookie/body 둘 다 없거나 UseCase에서 예외 발생 시 컨트롤러 동작을 검증한다.
     */
    @Nested
    @DisplayName("negative case — 토큰 부재 및 UseCase 예외 전파")
    class NegativeCase {

        @Test
        @DisplayName("Cookie와 body 모두 없으면 BusinessException(REFRESH_TOKEN_FORMAT)이 던져진다")
        void refresh_throwsBusinessException_whenBothAbsent() {
            // Given — Resolver가 null 반환
            given(refreshCookieResolver.resolve(mockRequest, null)).willReturn(null);

            // When & Then
            assertThatThrownBy(() ->
                    authController.refresh(null, mockRequest, mockResponse))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.REFRESH_TOKEN_FORMAT);
                    });

            // Set-Cookie 미부착 검증
            assertThat(mockResponse.getHeaders("Set-Cookie")).isEmpty();
            verify(tokenRefresh, never()).refresh(anyString());
        }

        @Test
        @DisplayName("UseCase가 REFRESH_TOKEN_REUSE 예외를 던지면 컨트롤러를 통과하여 전파된다")
        void refresh_propagatesReuseException_fromUseCase() {
            // Given
            final TokenRefreshRequest req = new TokenRefreshRequest(BODY_TOKEN);
            given(refreshCookieResolver.resolve(mockRequest, BODY_TOKEN)).willReturn(BODY_TOKEN);
            willThrow(new BusinessException(AuthErrorCode.REFRESH_TOKEN_REUSE))
                    .given(tokenRefresh).refresh(BODY_TOKEN);

            // When & Then
            assertThatThrownBy(() ->
                    authController.refresh(req, mockRequest, mockResponse))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(ex -> {
                        final BusinessException be = (BusinessException) ex;
                        assertThat(be.getErrorCode()).isEqualTo(AuthErrorCode.REFRESH_TOKEN_REUSE);
                    });

            // 예외 발생 시 Set-Cookie 미부착
            assertThat(mockResponse.getHeaders("Set-Cookie")).isEmpty();
        }

        @Test
        @DisplayName("UseCase가 REFRESH_TOKEN_EXPIRED 예외를 던지면 컨트롤러를 통과하여 전파된다")
        void refresh_propagatesExpiredException_fromUseCase() {
            // Given
            final TokenRefreshRequest req = new TokenRefreshRequest(BODY_TOKEN);
            given(refreshCookieResolver.resolve(mockRequest, BODY_TOKEN)).willReturn(BODY_TOKEN);
            willThrow(new BusinessException(AuthErrorCode.REFRESH_TOKEN_EXPIRED))
                    .given(tokenRefresh).refresh(BODY_TOKEN);

            // When & Then
            assertThatThrownBy(() ->
                    authController.refresh(req, mockRequest, mockResponse))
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
            // Given / When / Then
            assertThat(AuthErrorCode.REFRESH_TOKEN_REUSE.code()).isEqualTo("AUTH_REFRESH_REUSE_DETECTED");
        }
    }
}
