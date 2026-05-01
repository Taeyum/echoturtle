package kr.echoturtle.monolithicapp.user.api;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import kr.echoturtle.monolithicapp.user.dto.RoleChangeRequest;
import kr.echoturtle.monolithicapp.user.dto.RoleChangeResponse;
import kr.echoturtle.monolithicapp.user.dto.UserSearchResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link UserAdminController} method security 매트릭스 테스트.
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
@Import({
        GlobalExceptionHandler.class,
        ProblemDetailFactory.class,
        ClockConfig.class,
        UserAdminControllerSecurityTest.MethodSecurityTestConfig.class
})
@DisplayName("UserAdminController method security 매트릭스 테스트")
class UserAdminControllerSecurityTest {

    private static final UUID REQUESTER_ID = UUID.fromString("10000000-0000-0000-0000-000000000003");
    private static final UUID TARGET_ID = UUID.fromString("20000000-0000-0000-0000-000000000003");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private UserAdminService userAdminService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {

        @Bean
        SecurityFilterChain testSecurityFilterChain(final HttpSecurity http) throws Exception {
            http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .authorizeHttpRequests(registry -> registry.anyRequest().authenticated());
            return http.build();
        }
    }

    @Test
    @DisplayName("SUPER_ADMIN 은 사용자 검색 API를 호출할 수 있다")
    void superAdminCanSearchUser() throws Exception {
        // Given
        given(this.userAdminService.searchByEmail(eq(REQUESTER_ID), eq("target@example.com")))
                .willReturn(new UserSearchResponse(
                        TARGET_ID,
                        "target@example.com",
                        "USER",
                        List.of("ADMIN", "SUPER_ADMIN")
                ));

        // When / Then
        this.mockMvc.perform(get("/api/v1/admin/users/search")
                        .with(authentication(auth("SUPER_ADMIN")))
                        .param("email", "target@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TARGET_ID.toString()))
                .andExpect(jsonPath("$.email").value("target@example.com"))
                .andExpect(jsonPath("$.currentRole").value("USER"))
                .andExpect(jsonPath("$.availableRoles[0]").value("ADMIN"))
                .andExpect(jsonPath("$.availableRoles[1]").value("SUPER_ADMIN"));
    }

    @Test
    @DisplayName("ADMIN 은 사용자 검색 API 호출 시 403")
    void adminCannotSearchUser() throws Exception {
        this.mockMvc.perform(get("/api/v1/admin/users/search")
                        .with(authentication(auth("ADMIN")))
                        .param("email", "target@example.com"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(this.userAdminService);
    }

    @Test
    @DisplayName("USER 는 사용자 검색 API 호출 시 403")
    void userCannotSearchUser() throws Exception {
        this.mockMvc.perform(get("/api/v1/admin/users/search")
                        .with(authentication(auth("USER")))
                        .param("email", "target@example.com"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(this.userAdminService);
    }

    @Test
    @DisplayName("SUPER_ADMIN 은 role 변경 API를 호출하고 응답 body를 받는다")
    void superAdminCanChangeRole() throws Exception {
        // Given
        given(this.userAdminService.changeRole(eq(REQUESTER_ID), eq(TARGET_ID), eq("ADMIN")))
                .willReturn(new RoleChangeResponse(TARGET_ID, "target@example.com", "USER", "ADMIN", true));

        // When / Then
        this.mockMvc.perform(patch("/api/v1/admin/users/{userId}/role", TARGET_ID)
                        .with(authentication(auth("SUPER_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(this.objectMapper.writeValueAsString(new RoleChangeRequest("ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TARGET_ID.toString()))
                .andExpect(jsonPath("$.previousRole").value("USER"))
                .andExpect(jsonPath("$.newRole").value("ADMIN"))
                .andExpect(jsonPath("$.refreshTokenRevocationRequested").value(true));
    }

    private static UserAuthentication auth(final String role) {
        return new UserAuthentication(new UserPrincipal(REQUESTER_ID, role, "REGISTERED", null));
    }
}
