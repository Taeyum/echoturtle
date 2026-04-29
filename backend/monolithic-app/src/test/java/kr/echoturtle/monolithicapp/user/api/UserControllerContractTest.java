package kr.echoturtle.monolithicapp.user.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.ProfileUpdateResponse;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link UserController} 엔드포인트 contract 고정 테스트.
 *
 * <p>canonical({@code /api/v1/users/me})와 alias({@code /users/me})의 응답 동등성,
 * 401 envelope 구조, PATCH validation 400 envelope 구조를 고정한다.</p>
 *
 * @since 2026-04-26
 */
@WebMvcTest(
        controllers = UserController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class, ProblemDetailFactory.class, ClockConfig.class})
class UserControllerContractTest {

    private static final UUID USER_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    // -----------------------------------------------------------------------
    // 공통 픽스처 헬퍼
    // -----------------------------------------------------------------------

    private static UserAuthentication userAuth() {
        final UserPrincipal principal = new UserPrincipal(USER_ID, "USER", "ACTIVE", null);
        return new UserAuthentication(principal);
    }

    private static UserResponse stubUserResponse() {
        return new UserResponse(
                USER_ID, "REGISTERED", "USER", null,
                "test@example.com", "테스터닉네임",
                Instant.parse("2026-01-01T00:00:00Z"), null,
                Instant.parse("2026-04-26T00:00:00Z"),
                OffsetDateTime.parse("2026-01-01T00:00:00Z")
        );
    }

    // -----------------------------------------------------------------------
    // GET happy path — canonical & alias 동등성
    // -----------------------------------------------------------------------

    /**
     * canonical 경로와 alias 경로가 동일한 응답 구조를 반환함을 고정한다.
     */
    @Nested
    @DisplayName("GET /api/v1/users/me — canonical 경로 응답 contract")
    class GetCanonicalPath {

        @Test
        @DisplayName("GET canonical 경로는 200 UserResponse를 반환한다")
        void GET_canonical_path는_200_UserResponse() throws Exception {
            // Given
            given(userService.getMe(USER_ID)).willReturn(stubUserResponse());

            // When & Then
            mockMvc.perform(get("/api/v1/users/me")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(USER_ID.toString()))
                    .andExpect(jsonPath("$.nickname").value("테스터닉네임"))
                    .andExpect(jsonPath("$.accountState").value("REGISTERED"));
        }

        @Test
        @DisplayName("GET alias 경로는 canonical 경로와 동일한 응답 구조를 반환한다")
        void GET_alias_path는_canonical과_동일_응답() throws Exception {
            // Given
            given(userService.getMe(USER_ID)).willReturn(stubUserResponse());

            // When & Then
            mockMvc.perform(get("/users/me")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(USER_ID.toString()))
                    .andExpect(jsonPath("$.nickname").value("테스터닉네임"))
                    .andExpect(jsonPath("$.accountState").value("REGISTERED"));
        }
    }

    // -----------------------------------------------------------------------
    // GET negative — 401 envelope
    // -----------------------------------------------------------------------

    /**
     * 인증 없이 GET 요청 시 401 ProblemDetail envelope을 고정한다.
     */
    @Nested
    @DisplayName("인증 없음 — 401 envelope 고정")
    class UnauthorizedEnvelope {

        @Test
        @DisplayName("GET 인증 없으면 401을 반환한다")
        void GET_인증_없으면_401() throws Exception {
            // When & Then
            mockMvc.perform(get("/api/v1/users/me"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("PATCH 인증 없으면 401을 반환한다")
        void PATCH_인증_없으면_401() throws Exception {
            // When & Then
            mockMvc.perform(patch("/api/v1/users/me")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nickname\":\"새닉네임\"}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("DELETE 인증 없으면 401을 반환한다")
        void DELETE_인증_없으면_401() throws Exception {
            // When & Then
            mockMvc.perform(delete("/api/v1/users/me")
                            .with(csrf()))
                    .andExpect(status().isUnauthorized());
        }
    }

    // -----------------------------------------------------------------------
    // PATCH — validation 400 envelope
    // -----------------------------------------------------------------------

    /**
     * PATCH 요청의 Bean Validation 실패 시 400 ProblemDetail envelope을 고정한다.
     */
    @Nested
    @DisplayName("PATCH validation 400 envelope 고정")
    class PatchValidationEnvelope {

        @Test
        @DisplayName("nickname이 50자 초과이면 400 COMMON_003 envelope을 반환한다")
        void PATCH_nickname_50자_초과는_400_COMMON_003() throws Exception {
            // Given — 51자 nickname
            final String longNickname = "A".repeat(51);

            // When & Then
            mockMvc.perform(patch("/api/v1/users/me")
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nickname\":\"" + longNickname + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_003"))
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.errors").isArray());
        }

        @Test
        @DisplayName("PATCH 성공 시 200 응답과 nickname 필드가 존재한다")
        void PATCH_성공_시_200_nickname_응답() throws Exception {
            // Given
            given(userService.updateMyProfile(any(), any()))
                    .willReturn(new ProfileUpdateResponse(
                            USER_ID, "새닉네임", OffsetDateTime.parse("2026-04-26T12:00:00Z")));

            // When & Then
            mockMvc.perform(patch("/api/v1/users/me")
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"nickname\":\"새닉네임\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.nickname").value("새닉네임"))
                    .andExpect(jsonPath("$.id").isString());
        }
    }

    // -----------------------------------------------------------------------
    // PATCH /notifications (stub)
    // -----------------------------------------------------------------------

    /**
     * 알림 설정 stub 엔드포인트의 200 응답 contract를 고정한다.
     */
    @Nested
    @DisplayName("PATCH /api/v1/users/me/notifications — 알림 설정 stub contract")
    class NotificationStubEndpoint {

        @Test
        @DisplayName("updateMyNotificationSettings_엔드포인트는_success_true를_반환한다")
        void updateMyNotificationSettings_엔드포인트는_success_true를_반환한다() throws Exception {
            // Given
            final String requestBody = "{\"raidStart\": true, \"pointsEarned\": true, \"raidEnd\": false}";

            // When & Then
            mockMvc.perform(patch("/api/v1/users/me/notifications")
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }

        @Test
        @DisplayName("alias 경로도 동일하게 200 success true를 반환한다")
        void notifications_alias_경로도_200_success_true() throws Exception {
            // Given
            final String requestBody = "{\"raidStart\": false, \"pointsEarned\": false, \"raidEnd\": true}";

            // When & Then
            mockMvc.perform(patch("/users/me/notifications")
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true));
        }

        @Test
        @DisplayName("인증 없이 알림 설정 요청하면 401을 반환한다")
        void notifications_인증_없으면_401() throws Exception {
            // Given
            final String requestBody = "{\"raidStart\": true, \"pointsEarned\": true, \"raidEnd\": false}";

            // When & Then
            mockMvc.perform(patch("/api/v1/users/me/notifications")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody))
                    .andExpect(status().isUnauthorized());
        }
    }

    // -----------------------------------------------------------------------
    // DELETE
    // -----------------------------------------------------------------------

    /**
     * DELETE 요청의 204 응답을 고정한다.
     */
    @Nested
    @DisplayName("DELETE /api/v1/users/me — 204 응답 고정")
    class DeleteEndpoint {

        @Test
        @DisplayName("DELETE canonical 경로는 204 NoContent를 반환한다")
        void DELETE_canonical_path는_204_NoContent() throws Exception {
            // Given
            willDoNothing().given(userService).deactivateMe(USER_ID);

            // When & Then
            mockMvc.perform(delete("/api/v1/users/me")
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("DELETE alias 경로도 204 NoContent를 반환한다")
        void DELETE_alias_path도_204_NoContent() throws Exception {
            // Given
            willDoNothing().given(userService).deactivateMe(USER_ID);

            // When & Then
            mockMvc.perform(delete("/users/me")
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isNoContent());
        }
    }
}
