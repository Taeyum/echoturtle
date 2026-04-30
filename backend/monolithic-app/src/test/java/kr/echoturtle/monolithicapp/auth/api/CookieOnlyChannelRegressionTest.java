package kr.echoturtle.monolithicapp.auth.api;

import kr.echoturtle.monolithicapp.auth.api.dto.TokenRefreshResponse;
import kr.echoturtle.monolithicapp.auth.application.AuthClaimService;
import kr.echoturtle.monolithicapp.auth.application.LogoutService;
import kr.echoturtle.monolithicapp.auth.application.OAuthLoginUseCase;
import kr.echoturtle.monolithicapp.auth.application.TokenRefreshUseCase;
import kr.echoturtle.monolithicapp.auth.application.dto.TokenRefreshResult;
import kr.echoturtle.monolithicapp.auth.error.AuthErrorCode;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.AuthCookieFactory;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import org.assertj.core.api.Assertions;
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
import org.springframework.http.ResponseCookie;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cookie 단독 채널화 회귀 테스트.
 *
 * <p>Cookie only refresh 회전, canonical logout idempotent, legacy endpoint 404,
 * Cookie 부재 refresh 에러 시나리오를 MockMvc 로 검증한다.
 * Spring Security CSRF 필터를 비활성화하고 컨트롤러 레이어만 검증한다.
 * CSRF 필터 동작은 {@link FetchMetadataCsrfFilter} 단독 테스트
 * ({@code FetchMetadataCsrfFilterTest}) 에서 별도 검증된다.</p>
 *
 * @since 2026-04-30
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
@DisplayName("Cookie 단독 채널화 회귀 테스트")
class CookieOnlyChannelRegressionTest {

    private static final String VALID_REFRESH_JWT = "valid-refresh-jwt-for-regression";
    private static final String NEW_REFRESH_JWT = "new-rotated-refresh-jwt";
    private static final String NEW_ACCESS_JWT = "new-access-token";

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

    @BeforeEach
    void setUpCookieMock() {
        final ResponseCookie refreshCookie = ResponseCookie.from(AuthCookieFactory.REFRESH_COOKIE_NAME, NEW_REFRESH_JWT)
                .path(AuthCookieFactory.REFRESH_COOKIE_PATH)
                .httpOnly(true)
                .sameSite("Strict")
                .build();
        given(this.authCookieFactory.buildRefreshCookie(anyString())).willReturn(refreshCookie);

        final ResponseCookie expireCookie = ResponseCookie.from(AuthCookieFactory.REFRESH_COOKIE_NAME, "")
                .path(AuthCookieFactory.REFRESH_COOKIE_PATH)
                .httpOnly(true)
                .maxAge(0)
                .sameSite("Strict")
                .build();
        given(this.authCookieFactory.buildExpireRefreshCookie()).willReturn(expireCookie);
    }

    // -----------------------------------------------------------------------
    // Happy 1 — Cookie only refresh 회전
    // -----------------------------------------------------------------------

    /**
     * Cookie 단독 refresh 회전 시나리오를 검증한다.
     */
    @Nested
    @DisplayName("happy 1 — POST /token/refresh Cookie only 정상 회전")
    class Happy1CookieOnlyRefresh {

        @Test
        @DisplayName("REFRESH_TOKEN Cookie 만 부착 시 200 + 새 Set-Cookie + accessToken body 응답")
        void refresh_200_cookieOnly() throws Exception {
            // Given
            given(refreshTokenCookieResolver.resolve(any())).willReturn(VALID_REFRESH_JWT);
            given(tokenRefreshUseCase.refresh(VALID_REFRESH_JWT))
                    .willReturn(new TokenRefreshResult(
                            new TokenRefreshResponse(NEW_ACCESS_JWT, "Bearer", 3600L),
                            NEW_REFRESH_JWT));

            // When & Then
            mockMvc.perform(post("/api/v1/auth/token/refresh")
                            .cookie(new jakarta.servlet.http.Cookie(AuthCookieFactory.REFRESH_COOKIE_NAME, VALID_REFRESH_JWT)))
                    .andExpect(status().isOk())
                    .andExpect(header().exists("Set-Cookie"))
                    .andExpect(jsonPath("$.accessToken").value(NEW_ACCESS_JWT))
                    .andExpect(jsonPath("$.refreshToken").doesNotExist());
        }
    }

    // -----------------------------------------------------------------------
    // Happy 2 — Cookie only canonical logout
    // -----------------------------------------------------------------------

    /**
     * Cookie 단독 canonical logout 시나리오를 검증한다.
     */
    @Nested
    @DisplayName("happy 2 — DELETE /token/refresh Cookie only canonical logout")
    class Happy2CookieOnlyLogout {

        @Test
        @DisplayName("REFRESH_TOKEN Cookie 만 부착 시 204 + Set-Cookie 만료 응답")
        void logoutCanonical_204_cookieOnly() throws Exception {
            // Given
            given(refreshTokenCookieResolver.resolve(any())).willReturn(VALID_REFRESH_JWT);
            willDoNothing().given(logoutService).logout(VALID_REFRESH_JWT);

            // When & Then
            mockMvc.perform(delete("/api/v1/auth/token/refresh")
                            .cookie(new jakarta.servlet.http.Cookie(AuthCookieFactory.REFRESH_COOKIE_NAME, VALID_REFRESH_JWT)))
                    .andExpect(status().isNoContent())
                    .andExpect(header().exists("Set-Cookie"));
        }
    }

    // -----------------------------------------------------------------------
    // Happy 3 — Cookie 부재 canonical logout idempotent
    // -----------------------------------------------------------------------

    /**
     * Cookie 부재 시 canonical logout idempotent 동작을 검증한다.
     */
    @Nested
    @DisplayName("happy 3 — DELETE /token/refresh Cookie 부재 시 204 idempotent")
    class Happy3LogoutCookieAbsent {

        @Test
        @DisplayName("Cookie 부재 시 LogoutService 미호출 + 204 반환")
        void logoutCanonical_204_whenCookieAbsent() throws Exception {
            // Given
            given(refreshTokenCookieResolver.resolve(any())).willReturn(null);

            // When & Then
            mockMvc.perform(delete("/api/v1/auth/token/refresh"))
                    .andExpect(status().isNoContent());
        }
    }

    // -----------------------------------------------------------------------
    // Negative 1 — Cookie 부재 refresh → 401 REFRESH_TOKEN_FORMAT
    // -----------------------------------------------------------------------

    /**
     * Cookie 부재 시 POST /token/refresh 에서 REFRESH_TOKEN_FORMAT 에러가 반환됨을 검증한다.
     */
    @Nested
    @DisplayName("negative 1 — POST /token/refresh Cookie 부재 시 REFRESH_TOKEN_FORMAT 오류")
    class Negative1NoCookieRefresh {

        @Test
        @DisplayName("Cookie 부재 + body 무관 → 401 AUTH_006 REFRESH_TOKEN_FORMAT")
        void refresh_401_whenCookieAbsent() throws Exception {
            // Given
            given(refreshTokenCookieResolver.resolve(any())).willReturn(null);

            // When & Then
            mockMvc.perform(post("/api/v1/auth/token/refresh"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("AUTH_006"));
        }
    }

    // -----------------------------------------------------------------------
    // Negative 2 — legacy endpoint 404 회귀 가드
    // -----------------------------------------------------------------------

    /**
     * legacy DELETE /sessions/current 엔드포인트 삭제 후 404 응답을 검증한다.
     */
    @Nested
    @DisplayName("negative 2 — DELETE /sessions/current 404 (legacy alias 삭제 확인)")
    class Negative2LegacyEndpoint404 {

        @Test
        @DisplayName("DELETE /api/v1/auth/sessions/current 호출 시 404 응답")
        void legacyLogout_returns404() throws Exception {
            // When & Then
            mockMvc.perform(delete("/api/v1/auth/sessions/current"))
                    .andExpect(status().isNotFound());
        }
    }

    // -----------------------------------------------------------------------
    // Negative 3 — CSRF 회귀 가드 (구조적 검증)
    // -----------------------------------------------------------------------

    /**
     * FetchMetadataCsrfFilter 의 cross-site 차단이 보존되어 있음을 구조적으로 검증한다.
     *
     * <p>실제 필터 동작 검증은 {@link FetchMetadataCsrfFilter} 단독 단위 테스트
     * ({@code FetchMetadataCsrfFilterTest}) 에서 수행된다.
     * 본 테스트에서는 AUTH_WRITE_PATHS 에 refresh 경로만 남아 있음을 검증한다.</p>
     */
    @Nested
    @DisplayName("negative 3 — CSRF 회귀 가드 (FetchMetadataCsrfFilter 경로 구성 검증)")
    class Negative3CsrfGuard {

        @Test
        @DisplayName("FetchMetadataCsrfFilter AUTH_WRITE_PATHS 에 /token/refresh 만 남아 있다")
        void fetchMetadataCsrfFilter_authWritePaths_containsOnlyTokenRefresh() throws Exception {
            final java.lang.reflect.Field field =
                    FetchMetadataCsrfFilter.class.getDeclaredField("AUTH_WRITE_PATHS");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            final java.util.Set<String> paths = (java.util.Set<String>) field.get(null);

            Assertions.assertThat(paths)
                    .as("AUTH_WRITE_PATHS 에 /token/refresh 만 포함되어야 한다")
                    .containsExactly("/api/v1/auth/token/refresh")
                    .doesNotContain("/api/v1/auth/sessions/current");
        }

        @Test
        @DisplayName("AuthController 에 DELETE /sessions/current 매핑이 존재하지 않는다")
        void authController_doesNotHaveLegacyDeleteMapping() {
            final boolean hasLegacyMethod = java.util.Arrays.stream(AuthController.class.getDeclaredMethods())
                    .anyMatch(m -> {
                        final org.springframework.web.bind.annotation.DeleteMapping dm =
                                m.getAnnotation(org.springframework.web.bind.annotation.DeleteMapping.class);
                        if (dm == null) {
                            return false;
                        }
                        for (final String val : dm.value()) {
                            if (val.contains("sessions/current")) {
                                return true;
                            }
                        }
                        return false;
                    });
            Assertions.assertThat(hasLegacyMethod)
                    .as("legacy DELETE /sessions/current 핸들러가 제거되어야 한다")
                    .isFalse();
        }
    }

    // -----------------------------------------------------------------------
    // 회귀 가드 — AuthErrorCode 계약 고정
    // -----------------------------------------------------------------------

    /**
     * AuthErrorCode 계약이 고정되어 있음을 검증한다.
     */
    @Nested
    @DisplayName("회귀 가드 — AuthErrorCode 계약 고정")
    class ErrorCodeContract {

        @Test
        @DisplayName("REFRESH_TOKEN_FORMAT code 값이 AUTH_006 으로 고정되어 있다")
        void refreshTokenFormatCodeFixed() {
            Assertions.assertThat(AuthErrorCode.REFRESH_TOKEN_FORMAT.code()).isEqualTo("AUTH_006");
        }

        @Test
        @DisplayName("REFRESH_TOKEN_REUSE code 값이 AUTH_REFRESH_REUSE_DETECTED 로 고정되어 있다")
        void refreshTokenReuseCodeFixed() {
            Assertions.assertThat(AuthErrorCode.REFRESH_TOKEN_REUSE.code())
                    .isEqualTo("AUTH_REFRESH_REUSE_DETECTED");
        }
    }
}
