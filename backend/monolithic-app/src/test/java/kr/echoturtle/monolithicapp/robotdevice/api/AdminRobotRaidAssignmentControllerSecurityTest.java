package kr.echoturtle.monolithicapp.robotdevice.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.robotdevice.application.RobotDeviceAdminService;
import kr.echoturtle.monolithicapp.robotdevice.error.RobotDeviceErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link AdminRobotRaidAssignmentController} 의 method security + 컨트롤러 핵심 흐름 테스트.
 *
 * <p>WebMvc slice + {@link EnableMethodSecurity} 로 {@code @PreAuthorize("hasRole('SUPER_ADMIN')")}
 * 가 실제 라우팅을 차단/허용하는지 검증하고, SUPER_ADMIN 호출 시 application service 가
 * 호출되어 204 / 404 / 400 응답이 만들어지는지 확인한다.</p>
 *
 * @since 2026-05-26
 */
@WebMvcTest(
        controllers = AdminRobotRaidAssignmentController.class,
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
        AdminRobotRaidAssignmentControllerSecurityTest.MethodSecurityTestConfig.class
})
@DisplayName("AdminRobotRaidAssignmentController security + 흐름 테스트")
class AdminRobotRaidAssignmentControllerSecurityTest {

    private static final UUID REQUESTER_ID = UUID.fromString("10000000-0000-0000-0000-000000000099");
    private static final String ROBOT_CODE = "TURTLE-001";
    private static final UUID RAID_ID = UUID.fromString("20000000-0000-0000-0000-000000000099");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RobotDeviceAdminService robotDeviceAdminService;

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
    @DisplayName("SUPER_ADMIN 가 정상 robotCode + raidId 로 호출하면 204 + service 1회 호출")
    void assignRaid_success() throws Exception {
        // Given
        willDoNothing().given(this.robotDeviceAdminService).assignRaid(eq(ROBOT_CODE), eq(RAID_ID));

        // When / Then
        this.mockMvc.perform(post("/api/v1/admin/robots/{robotId}/assign-raid/{raidId}", ROBOT_CODE, RAID_ID)
                        .with(authentication(auth("SUPER_ADMIN"))))
                .andExpect(status().isNoContent());

        then(this.robotDeviceAdminService).should().assignRaid(eq(ROBOT_CODE), eq(RAID_ID));
    }

    @Test
    @DisplayName("매칭 robot 없으면 BusinessException → 404 (RDE_001)")
    void assignRaid_robot_not_found() throws Exception {
        // Given
        willThrow(new BusinessException(RobotDeviceErrorCode.DEVICE_NOT_FOUND))
                .given(this.robotDeviceAdminService).assignRaid(eq(ROBOT_CODE), eq(RAID_ID));

        // When / Then
        this.mockMvc.perform(post("/api/v1/admin/robots/{robotId}/assign-raid/{raidId}", ROBOT_CODE, RAID_ID)
                        .with(authentication(auth("SUPER_ADMIN"))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("이미 raid 가 할당된 robot 도 새 raidId 로 호출하면 204 (재할당 = 덮어쓰기)")
    void assignRaid_overwrites_existing() throws Exception {
        // Given
        final UUID newRaidId = UUID.fromString("20000000-0000-0000-0000-000000000100");
        willDoNothing().given(this.robotDeviceAdminService).assignRaid(eq(ROBOT_CODE), eq(newRaidId));

        // When / Then
        this.mockMvc.perform(post("/api/v1/admin/robots/{robotId}/assign-raid/{raidId}", ROBOT_CODE, newRaidId)
                        .with(authentication(auth("SUPER_ADMIN"))))
                .andExpect(status().isNoContent());

        then(this.robotDeviceAdminService).should().assignRaid(eq(ROBOT_CODE), eq(newRaidId));
    }

    @Test
    @DisplayName("USER role 은 호출 시 403 + service 호출 X")
    void assignRaid_userRoleForbidden() throws Exception {
        this.mockMvc.perform(post("/api/v1/admin/robots/{robotId}/assign-raid/{raidId}", ROBOT_CODE, RAID_ID)
                        .with(authentication(auth("USER"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(this.robotDeviceAdminService);
    }

    @Test
    @DisplayName("ADMIN role 도 호출 시 403 (SUPER_ADMIN 단독)")
    void assignRaid_adminRoleForbidden() throws Exception {
        this.mockMvc.perform(post("/api/v1/admin/robots/{robotId}/assign-raid/{raidId}", ROBOT_CODE, RAID_ID)
                        .with(authentication(auth("ADMIN"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(this.robotDeviceAdminService);
    }

    @Test
    @DisplayName("raidId 가 UUID 형식이 아니면 400 + service 호출 X")
    void assignRaid_invalidRaidUuid() throws Exception {
        this.mockMvc.perform(post("/api/v1/admin/robots/{robotId}/assign-raid/{raidId}", ROBOT_CODE, "not-a-uuid")
                        .with(authentication(auth("SUPER_ADMIN"))))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(this.robotDeviceAdminService);
    }

    private static UserAuthentication auth(final String role) {
        return new UserAuthentication(new UserPrincipal(REQUESTER_ID, role, "REGISTERED", null));
    }
}
