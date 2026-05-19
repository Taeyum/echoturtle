package kr.echoturtle.auth.api;

import java.util.UUID;
import kr.echoturtle.auth.application.AuthClaimService;
import kr.echoturtle.auth.application.dto.ClaimResponse;
import kr.echoturtle.auth.infrastructure.config.SecurityConfig;
import kr.echoturtle.auth.application.UserServiceUnavailableException;
import kr.echoturtle.common.web.CommonWebAutoConfiguration;
import kr.echoturtle.common.web.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link AuthClaimController} 슬라이스 테스트.
 *
 * <p>POST /api/v1/auth/guest/claim 의 Happy/Edge/Negative 케이스를 검증한다.
 * X-User-Id 헤더 기반 userId 추출 및 쿠키 처리를 포함한다.</p>
 *
 * <p>SecurityConfig 의 {@code @ConditionalOnMissingBean} fallback 이 no-op 필터를 등록하므로
 * ({@code shouldNotFilter=true}), 슬라이스 컨텍스트에서 X-User-Id 헤더는 제거되지 않는다.</p>
 *
 * @since 2026-05-19
 */
@WebMvcTest(AuthClaimController.class)
@Import({SecurityConfig.class, CommonWebAutoConfiguration.class, GlobalExceptionHandler.class,
        AuthCookieFactory.class, AuthExceptionHandler.class})
@MockitoBean(types = JpaMetamodelMappingContext.class)
@TestPropertySource(properties = {
        "app.security.jwt.access-ttl-seconds=3600",
        "app.security.jwt.refresh-ttl-seconds=1209600",
        "cookie.secure=false",
        "echoturtle.security.trusted-header-stripping.enabled=false"
})
@DisplayName("AuthClaimController 슬라이스 테스트")
class AuthClaimControllerSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthClaimService authClaimService;

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID GUEST_ID = UUID.randomUUID();

    // ── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy Path: 정상 흡수")
    class HappyPath {

        @Test
        @DisplayName("X-User-Id 헤더 + GUEST_SESSION 쿠키 있음 → 200 + claimedGuestId 반환")
        void claim_withHeader_andCookie_200() throws Exception {
            when(authClaimService.claim(eq(USER_ID), any()))
                    .thenReturn(new ClaimResponse(USER_ID, GUEST_ID, true));

            mockMvc.perform(post("/api/v1/auth/guest/claim")
                            .header("X-User-Id", USER_ID.toString())
                            .cookie(new jakarta.servlet.http.Cookie("GUEST_SESSION", "opaque-value"))
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.userId").value(USER_ID.toString()))
                    .andExpect(jsonPath("$.claimedGuestId").value(GUEST_ID.toString()))
                    .andExpect(jsonPath("$.invalidateGuestSession").value(true));
        }

        @Test
        @DisplayName("쿠키 없을 때 stale 정리 응답 (claimedGuestId=null) 반환")
        void claim_noCookie_staleCleanup_200() throws Exception {
            when(authClaimService.claim(eq(USER_ID), isNull()))
                    .thenReturn(new ClaimResponse(USER_ID, null, true));

            mockMvc.perform(post("/api/v1/auth/guest/claim")
                            .header("X-User-Id", USER_ID.toString())
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.userId").value(USER_ID.toString()))
                    .andExpect(jsonPath("$.claimedGuestId").isEmpty())
                    .andExpect(jsonPath("$.invalidateGuestSession").value(true));
        }

        @Test
        @DisplayName("정상 흡수 시 Set-Cookie GUEST_SESSION='' Max-Age=0 헤더가 포함된다")
        void claim_success_expireGuestCookieSet() throws Exception {
            when(authClaimService.claim(eq(USER_ID), any()))
                    .thenReturn(new ClaimResponse(USER_ID, GUEST_ID, true));

            mockMvc.perform(post("/api/v1/auth/guest/claim")
                            .header("X-User-Id", USER_ID.toString())
                            .cookie(new jakarta.servlet.http.Cookie("GUEST_SESSION", "opaque-value"))
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(result -> {
                        final String setCookie = result.getResponse().getHeader("Set-Cookie");
                        org.assertj.core.api.Assertions.assertThat(setCookie)
                                .contains("GUEST_SESSION")
                                .contains("Max-Age=0");
                    });
        }
    }

    // ── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge Case: 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("invalidateGuestSession=false 이면 Set-Cookie GUEST_SESSION 헤더가 없다")
        void claim_noInvalidate_noExpireCookie() throws Exception {
            when(authClaimService.claim(eq(USER_ID), any()))
                    .thenReturn(new ClaimResponse(USER_ID, GUEST_ID, false));

            mockMvc.perform(post("/api/v1/auth/guest/claim")
                            .header("X-User-Id", USER_ID.toString())
                            .cookie(new jakarta.servlet.http.Cookie("GUEST_SESSION", "opaque-value"))
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(result -> {
                        final String setCookie = result.getResponse().getHeader("Set-Cookie");
                        if (setCookie != null) {
                            org.assertj.core.api.Assertions.assertThat(setCookie)
                                    .as("invalidateGuestSession=false 이면 GUEST_SESSION 쿠키를 만료시키지 않아야 한다")
                                    .doesNotContain("GUEST_SESSION");
                        }
                    });
        }

        @Test
        @DisplayName("다른 이름의 쿠키만 있을 때 guestCookieValue=null 로 서비스 호출된다")
        void claim_otherCookieOnly_nullGuestValue() throws Exception {
            when(authClaimService.claim(eq(USER_ID), isNull()))
                    .thenReturn(new ClaimResponse(USER_ID, null, true));

            mockMvc.perform(post("/api/v1/auth/guest/claim")
                            .header("X-User-Id", USER_ID.toString())
                            .cookie(new jakarta.servlet.http.Cookie("OTHER_COOKIE", "value"))
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk());
        }
    }

    // ── Negative Test (30%) ──────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative Test: 실패 시나리오")
    class NegativeTest {

        @Test
        @DisplayName("X-User-Id 헤더 없음 → 401 TOKEN_INVALID")
        void claim_noUserIdHeader_401() throws Exception {
            mockMvc.perform(post("/api/v1/auth/guest/claim")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("X-User-Id 가 유효하지 않은 UUID 형식 → 401 TOKEN_INVALID")
        void claim_invalidUuidHeader_401() throws Exception {
            mockMvc.perform(post("/api/v1/auth/guest/claim")
                            .header("X-User-Id", "not-a-uuid")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("user-service 장애 시 503 응답")
        void claim_userServiceUnavailable_503() throws Exception {
            when(authClaimService.claim(any(), any()))
                    .thenThrow(new UserServiceUnavailableException("user-service 503"));

            mockMvc.perform(post("/api/v1/auth/guest/claim")
                            .header("X-User-Id", USER_ID.toString())
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isServiceUnavailable());
        }
    }
}
