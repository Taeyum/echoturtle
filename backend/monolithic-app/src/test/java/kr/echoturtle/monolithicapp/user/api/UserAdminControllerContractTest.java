package kr.echoturtle.monolithicapp.user.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.user.application.UserAdminService;
import kr.echoturtle.monolithicapp.user.dto.RoleChangeResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link UserAdminController} 역할 변경 endpoint contract 테스트.
 *
 * @since 2026-05-01
 */
@WebMvcTest(
        controllers = UserAdminController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class})
@DisplayName("UserAdminController 역할 변경 contract 테스트")
class UserAdminControllerContractTest {

    private static final UUID REQUESTER_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID TARGET_ID = UUID.fromString("20000000-0000-0000-0000-000000000001");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserAdminService userAdminService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    @Test
    @DisplayName("PATCH /api/v1/admin/users/{userId}/role 은 역할 변경 결과를 반환한다")
    void patchRole_returnsRoleChangeResponse() throws Exception {
        // Given
        given(this.userAdminService.changeRole(eq(REQUESTER_ID), eq(TARGET_ID), eq("ADMIN")))
                .willReturn(new RoleChangeResponse(TARGET_ID, "target@example.com", "USER", "ADMIN", true));

        // When & Then
        this.mockMvc.perform(patch("/api/v1/admin/users/{userId}/role", TARGET_ID)
                        .with(authentication(superAdminAuth()))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newRole\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TARGET_ID.toString()))
                .andExpect(jsonPath("$.email").value("target@example.com"))
                .andExpect(jsonPath("$.previousRole").value("USER"))
                .andExpect(jsonPath("$.newRole").value("ADMIN"))
                .andExpect(jsonPath("$.refreshTokenRevocationRequested").value(true));
    }

    @Test
    @DisplayName("newRole 이 허용 목록 밖이면 COMMON_003 검증 실패를 반환한다")
    void patchRole_whenNewRoleInvalid_returnsValidationError() throws Exception {
        // When & Then
        this.mockMvc.perform(patch("/api/v1/admin/users/{userId}/role", TARGET_ID)
                        .with(authentication(superAdminAuth()))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newRole\":\"OWNER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_003"))
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(this.userAdminService);
    }

    private static UserAuthentication superAdminAuth() {
        final UserPrincipal principal = new UserPrincipal(REQUESTER_ID, "SUPER_ADMIN", "ACTIVE", null);
        return new UserAuthentication(principal);
    }
}
