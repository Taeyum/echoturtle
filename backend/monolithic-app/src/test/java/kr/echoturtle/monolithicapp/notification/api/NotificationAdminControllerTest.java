package kr.echoturtle.monolithicapp.notification.api;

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
import kr.echoturtle.monolithicapp.notification.api.dto.CreateNotificationRequest;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationCreateResult;
import kr.echoturtle.monolithicapp.notification.application.service.NotificationAdminService;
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

import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link NotificationAdminController} Web layer 계약을 검증한다.
 *
 * @since 2026-05-07
 */
@WebMvcTest(
        controllers = NotificationAdminController.class,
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
        NotificationAdminControllerTest.MethodSecurityTestConfig.class
})
@DisplayName("NotificationAdminController 테스트")
class NotificationAdminControllerTest {

    private static final UUID REQUESTER_ID = UUID.fromString("10000000-0000-0000-0000-000000000221");
    private static final UUID TARGET_USER_ID = UUID.fromString("20000000-0000-0000-0000-000000000221");
    private static final UUID NOTIFICATION_ID = UUID.fromString("30000000-0000-0000-0000-000000000221");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private NotificationAdminService notificationAdminService;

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
    @DisplayName("SUPER_ADMIN은 알림 생성 시 201과 생성 ID를 받는다")
    void superAdminCanCreateNotification() throws Exception {
        given(this.notificationAdminService.create(eq(REQUESTER_ID), any()))
                .willReturn(new NotificationCreateResult(NOTIFICATION_ID, true));

        this.mockMvc.perform(post("/api/v1/admin/notifications")
                        .with(authentication(auth("SUPER_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(this.objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.notificationId").value(NOTIFICATION_ID.toString()))
                .andExpect(jsonPath("$.created").value(true));

        verify(this.notificationAdminService).create(eq(REQUESTER_ID), any());
    }

    @Test
    @DisplayName("dedup 중복이면 200과 created=false를 반환한다")
    void duplicateDedupReturnsOk() throws Exception {
        given(this.notificationAdminService.create(eq(REQUESTER_ID), any()))
                .willReturn(new NotificationCreateResult(null, false));

        this.mockMvc.perform(post("/api/v1/admin/notifications")
                        .with(authentication(auth("SUPER_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(this.objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationId").doesNotExist())
                .andExpect(jsonPath("$.created").value(false));
    }

    @Test
    @DisplayName("USER는 알림 생성 API를 호출할 수 없다")
    void userCannotCreateNotification() throws Exception {
        this.mockMvc.perform(post("/api/v1/admin/notifications")
                        .with(authentication(auth("USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(this.objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isForbidden());

        verifyNoInteractions(this.notificationAdminService);
    }

    @Test
    @DisplayName("필수 필드가 누락되면 400을 반환한다")
    void missingRequiredFieldReturnsBadRequest() throws Exception {
        final Map<String, Object> request = Map.of(
                "userId", TARGET_USER_ID.toString(),
                "type", "RAID_END",
                "body", "참여한 레이드가 종료되었습니다."
        );

        this.mockMvc.perform(post("/api/v1/admin/notifications")
                        .with(authentication(auth("SUPER_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(this.objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(this.notificationAdminService);
    }

    private static CreateNotificationRequest validRequest() {
        return new CreateNotificationRequest(
                TARGET_USER_ID,
                "RAID_END",
                "레이드가 종료됐어요",
                "참여한 레이드가 종료되었습니다.",
                "/raid/018f2c3e-7a7c-7000-8000-000000000201",
                Map.of("raidId", "018f2c3e-7a7c-7000-8000-000000000201")
        );
    }

    private static UserAuthentication auth(final String role) {
        return new UserAuthentication(new UserPrincipal(REQUESTER_ID, role, "REGISTERED", null));
    }
}
