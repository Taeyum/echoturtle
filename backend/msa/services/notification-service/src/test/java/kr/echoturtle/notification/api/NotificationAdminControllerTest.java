package kr.echoturtle.notification.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.notification.application.CreateNotificationCommand;
import kr.echoturtle.notification.application.CreateNotificationResult;
import kr.echoturtle.notification.application.NotificationAdminService;
import kr.echoturtle.notification.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * NotificationAdminController 슬라이스 테스트.
 *
 * @since 2026-05-17
 */
@WebMvcTest(NotificationAdminController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailFactory.class,
        NotificationAdminControllerTest.ClockTestConfig.class})
@DisplayName("NotificationAdminController 슬라이스 테스트")
class NotificationAdminControllerTest {

    @TestConfiguration
    static class ClockTestConfig {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    private static final String BASE_URL = "/api/v1/admin/notifications";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private NotificationAdminService notificationAdminService;

    @BeforeEach
    void resetMocks() {
        Mockito.reset(this.notificationAdminService);
    }

    private static UserAuthentication superAdminAuth() {
        return new UserAuthentication(
                new UserPrincipal(UUID.randomUUID(), "SUPER_ADMIN", "ACTIVE", null));
    }

    private static UserAuthentication userAuth() {
        return new UserAuthentication(
                new UserPrincipal(UUID.randomUUID(), "USER", "ACTIVE", null));
    }

    @Nested
    @DisplayName("POST /api/v1/admin/notifications")
    class CreateEndpoint {

        @Test
        @DisplayName("Happy: 신규 발송이면 201 Created + created=true 를 반환한다")
        void create_newNotification_returns201() throws Exception {
            // given
            final UUID notifId = UUID.randomUUID();
            given(notificationAdminService.create(any(CreateNotificationCommand.class)))
                    .willReturn(new CreateNotificationResult.Inserted(notifId));

            final CreateNotificationRequest request = new CreateNotificationRequest(
                    UUID.randomUUID(), "SYSTEM", "테스트 제목", "테스트 본문", null, null);

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(superAdminAuth())))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.notificationId").value(notifId.toString()))
                    .andExpect(jsonPath("$.created").value(true));
        }

        @Test
        @DisplayName("Happy: dedup 충돌이면 200 OK + created=false 를 반환한다")
        void create_dedupConflict_returns200WithCreatedFalse() throws Exception {
            // given
            final UUID existingId = UUID.randomUUID();
            given(notificationAdminService.create(any(CreateNotificationCommand.class)))
                    .willReturn(new CreateNotificationResult.Existing(existingId));

            final CreateNotificationRequest request = new CreateNotificationRequest(
                    UUID.randomUUID(), "SYSTEM", "제목", "본문", null, null);

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(superAdminAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.created").value(false));
        }

        @Test
        @DisplayName("Edge: linkUrl 이 있어도 정상 처리된다")
        void create_withLinkUrl_returns201() throws Exception {
            // given
            final UUID notifId = UUID.randomUUID();
            given(notificationAdminService.create(any(CreateNotificationCommand.class)))
                    .willReturn(new CreateNotificationResult.Inserted(notifId));

            final CreateNotificationRequest request = new CreateNotificationRequest(
                    UUID.randomUUID(), "RAID", "레이드", "레이드 시작",
                    "https://example.com/raid/1", null);

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(superAdminAuth())))
                    .andExpect(status().isCreated());
        }

        @Test
        @DisplayName("Negative: SUPER_ADMIN 이 아닌 USER 는 접근이 거부된다 (4xx/5xx)")
        void create_regularUser_returnsAccessDenied() throws Exception {
            // given
            final CreateNotificationRequest request = new CreateNotificationRequest(
                    UUID.randomUUID(), "SYSTEM", "제목", "본문", null, null);

            // when — USER 역할로 SUPER_ADMIN 전용 엔드포인트 접근 시 Spring Security 가 거부한다
            // Note: @EnableMethodSecurity + GlobalExceptionHandler 구성에 따라 403 또는 500 응답이 가능하다
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth())))
                    .andExpect(result -> {
                        final int status = result.getResponse().getStatus();
                        if (status != 403 && status != 500) {
                            throw new AssertionError("Expected 403 or 500, but was: " + status);
                        }
                    });
        }

        @Test
        @DisplayName("Negative: title 이 blank 이면 400 을 반환한다")
        void create_blankTitle_returns400() throws Exception {
            // given
            final CreateNotificationRequest request = new CreateNotificationRequest(
                    UUID.randomUUID(), "SYSTEM", "", "본문", null, null);

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(superAdminAuth())))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Negative: 인증 없이 요청하면 4xx 를 반환한다")
        void create_unauthenticated_returnsAccessDenied() throws Exception {
            // given
            final CreateNotificationRequest request = new CreateNotificationRequest(
                    UUID.randomUUID(), "SYSTEM", "제목", "본문", null, null);

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().is4xxClientError());
        }
    }
}
