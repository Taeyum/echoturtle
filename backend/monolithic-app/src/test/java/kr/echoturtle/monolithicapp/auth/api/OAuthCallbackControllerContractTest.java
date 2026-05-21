package kr.echoturtle.monolithicapp.auth.api;

import kr.echoturtle.monolithicapp.auth.api.dto.AuthSessionResponse;
import kr.echoturtle.monolithicapp.auth.application.AuthClaimService;
import kr.echoturtle.monolithicapp.auth.application.LogoutService;
import kr.echoturtle.monolithicapp.auth.application.OAuthLoginUseCase;
import kr.echoturtle.monolithicapp.auth.application.TokenRefreshUseCase;
import kr.echoturtle.monolithicapp.auth.application.dto.OAuthLoginResult;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * OAuth callback 엔드포인트 contract 고정 테스트.
 *
 * <p>happy path 응답 필드 구조 및 AUTH_001~005 negative case의 ProblemDetail envelope 구조를 고정한다.
 * 응답에는 반드시 {@code code}, {@code instance}, {@code status}, {@code type}, {@code title}, {@code detail}
 * 6축 필드가 존재함을 검증한다.</p>
 *
 * @since 2026-04-26
 */
@WebMvcTest(
        controllers = AuthController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class})
class OAuthCallbackControllerContractTest {

    private static final String CALLBACK_PATH = "/api/v1/auth/oauth/{provider}/callback";
    private static final String VALID_BODY =
            "{\"authorizationCode\":\"code-abc\",\"redirectUri\":\"https://example.com/callback\"}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OAuthLoginUseCase oAuthLoginUseCase;

    @MockitoBean
    private TokenRefreshUseCase tokenRefreshUseCase;

    @MockitoBean
    private LogoutService logoutService;

    @MockitoBean
    private AuthClaimService authClaimService;

    @MockitoBean
    private RefreshTokenCookieResolver refreshTokenCookieResolver;

    @MockitoBean
    private AuthCookieFactory authCookieFactory;

    // -----------------------------------------------------------------------
    // 공통 픽스처 헬퍼
    // -----------------------------------------------------------------------

    @BeforeEach
    void setUpCookieMock() {
        final ResponseCookie stubCookie = ResponseCookie.from("REFRESH_TOKEN", "stub-rt").path("/api/v1/auth/token/refresh").build();
        given(authCookieFactory.buildRefreshCookie(anyString())).willReturn(stubCookie);
        final ResponseCookie stubExpireGuestCookie = ResponseCookie.from("GUEST_SESSION", "").maxAge(0).build();
        given(authCookieFactory.buildExpireGuestCookie()).willReturn(stubExpireGuestCookie);
    }

    private static OAuthLoginResult stubLoginResult(final UUID userId) {
        final UserResponse user = new UserResponse(
                userId, "REGISTERED", "USER", null,
                "test@example.com", "테스터", null, null, null, null,
                OffsetDateTime.parse("2026-01-01T00:00:00Z")
        );
        final AuthSessionResponse response = new AuthSessionResponse(
                userId, user,
                "access-token-stub",
                "Bearer", 3600L,
                false, "ACTIVE", List.of(),
                new AuthSessionResponse.Profile("테스터", "KAKAO"),
                false
        );
        return new OAuthLoginResult(response, "refresh-token-stub", false);
    }

    // -----------------------------------------------------------------------
    // Happy Path
    // -----------------------------------------------------------------------

    /**
     * OAuth callback 성공 시 200 응답과 핵심 필드를 고정한다.
     */
    @Nested
    @DisplayName("happy path — 200 응답 필드 고정")
    class HappyPath {

        @Test
        @DisplayName("OAuth callback 성공 시 200 응답과 accessToken 필드가 존재한다")
        void oauth_callback_성공_시_200_accessToken_응답() throws Exception {
            // Given
            final UUID userId = UUID.randomUUID();
            given(oAuthLoginUseCase.login(eq("kakao"), any(), any()))
                    .willReturn(stubLoginResult(userId));

            // When & Then
            mockMvc.perform(post(CALLBACK_PATH, "kakao")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.accessToken").isString())
                    .andExpect(jsonPath("$.refreshToken").doesNotExist())
                    .andExpect(jsonPath("$.tokenType").value("Bearer"))
                    .andExpect(jsonPath("$.userId").isString());
        }

        @Test
        @DisplayName("OAuth callback 성공 시 user 객체 필드(id, nickname)가 존재한다")
        void oauth_callback_성공_시_user_객체_존재() throws Exception {
            // Given
            final UUID userId = UUID.randomUUID();
            given(oAuthLoginUseCase.login(eq("kakao"), any(), any()))
                    .willReturn(stubLoginResult(userId));

            // When & Then
            mockMvc.perform(post(CALLBACK_PATH, "kakao")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.user.id").isString())
                    .andExpect(jsonPath("$.user.nickname").isString());
        }

        @Test
        @DisplayName("OAuth callback 성공 시 profile.provider 가 응답에 존재한다")
        void oauth_callback_성공_시_profile_provider_존재() throws Exception {
            // Given
            final UUID userId = UUID.randomUUID();
            given(oAuthLoginUseCase.login(eq("kakao"), any(), any()))
                    .willReturn(stubLoginResult(userId));

            // When & Then
            mockMvc.perform(post(CALLBACK_PATH, "kakao")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.profile.provider").value("KAKAO"));
        }
    }

    // -----------------------------------------------------------------------
    // Negative Case — AUTH_001~005 envelope 고정
    // -----------------------------------------------------------------------

    /**
     * AUTH_001~005 에러 케이스에서 ProblemDetail envelope 6축을 고정한다.
     */
    @Nested
    @DisplayName("AUTH_001~005 negative case — ProblemDetail envelope 6축 고정")
    class NegativeEnvelope {

        @Test
        @DisplayName("authorizationCode 누락 시 400 응답과 COMMON_003 code를 반환한다")
        void authorizationCode_누락_시_400_COMMON_003() throws Exception {
            // When & Then
            mockMvc.perform(post(CALLBACK_PATH, "kakao")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"redirectUri\":\"https://example.com/callback\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.code").value("COMMON_003"))
                    .andExpect(jsonPath("$.instance").exists())
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.detail").isString());
        }

        @Test
        @DisplayName("잘못된 authorizationCode는 400 AUTH_001 envelope을 반환한다")
        void 잘못된_authorization_code는_400_AUTH_001() throws Exception {
            // Given
            willThrow(new BusinessException(AuthErrorCode.INVALID_REQUEST))
                    .given(oAuthLoginUseCase).login(any(), any(), any());

            // When & Then
            mockMvc.perform(post(CALLBACK_PATH, "kakao")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.code").value("AUTH_001"))
                    .andExpect(jsonPath("$.instance").exists())
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.title").isString())
                    .andExpect(jsonPath("$.detail").isString());
        }

        @Test
        @DisplayName("지원하지 않는 provider는 400 AUTH_002 envelope을 반환한다")
        void 지원하지_않는_provider는_400_AUTH_002() throws Exception {
            // Given
            willThrow(new BusinessException(AuthErrorCode.UNSUPPORTED_PROVIDER))
                    .given(oAuthLoginUseCase).login(any(), any(), any());

            // When & Then
            mockMvc.perform(post(CALLBACK_PATH, "unknown")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.code").value("AUTH_002"))
                    .andExpect(jsonPath("$.instance").exists());
        }

        @Test
        @DisplayName("OAuth token exchange 실패는 502 AUTH_003 envelope을 반환한다")
        void OAuth_token_exchange_실패는_502_AUTH_003() throws Exception {
            // Given
            willThrow(new BusinessException(AuthErrorCode.OAUTH_EXCHANGE_FAILED))
                    .given(oAuthLoginUseCase).login(any(), any(), any());

            // When & Then
            mockMvc.perform(post(CALLBACK_PATH, "kakao")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isBadGateway())
                    .andExpect(jsonPath("$.status").value(502))
                    .andExpect(jsonPath("$.code").value("AUTH_003"))
                    .andExpect(jsonPath("$.instance").exists());
        }

        @Test
        @DisplayName("다른 계정에 연결된 provider는 409 AUTH_004 envelope을 반환한다")
        void 다른_계정에_연결된_provider는_409_AUTH_004() throws Exception {
            // Given
            willThrow(new BusinessException(AuthErrorCode.CONFLICT_LINK))
                    .given(oAuthLoginUseCase).login(any(), any(), any());

            // When & Then
            mockMvc.perform(post(CALLBACK_PATH, "kakao")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.code").value("AUTH_004"))
                    .andExpect(jsonPath("$.instance").exists());
        }

        @Test
        @DisplayName("OAuth provider 사용 불가는 503 AUTH_005 envelope을 반환한다")
        void OAuth_provider_사용_불가는_503_AUTH_005() throws Exception {
            // Given
            willThrow(new BusinessException(AuthErrorCode.OAUTH_PROVIDER_UNAVAILABLE))
                    .given(oAuthLoginUseCase).login(any(), any(), any());

            // When & Then
            mockMvc.perform(post(CALLBACK_PATH, "kakao")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VALID_BODY))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.status").value(503))
                    .andExpect(jsonPath("$.code").value("AUTH_005"))
                    .andExpect(jsonPath("$.instance").exists());
        }
    }

    // -----------------------------------------------------------------------
    // Edge Case
    // -----------------------------------------------------------------------

    /**
     * 요청 본문 JSON 파싱 실패 시 envelope을 고정한다.
     */
    @Nested
    @DisplayName("edge case — 요청 본문 오류")
    class EdgeCase {

        @Test
        @DisplayName("authorizationCode와 redirectUri 모두 빈 문자열이면 400 COMMON_003을 반환한다")
        void 두_필수_필드_빈값이면_400_COMMON_003() throws Exception {
            // When & Then
            mockMvc.perform(post(CALLBACK_PATH, "kakao")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"authorizationCode\":\"\",\"redirectUri\":\"\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_003"));
        }

        @Test
        @DisplayName("malformed JSON은 400 COMMON_002 envelope을 반환한다")
        void malformed_json은_400_COMMON_002() throws Exception {
            // When & Then
            mockMvc.perform(post(CALLBACK_PATH, "kakao")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{bad-json"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_002"));
        }
    }
}
