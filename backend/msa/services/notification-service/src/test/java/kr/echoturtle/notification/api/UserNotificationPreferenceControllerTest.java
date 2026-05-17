package kr.echoturtle.notification.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.notification.application.NotificationPreferencePatchCommand;
import kr.echoturtle.notification.application.NotificationPreferenceService;
import kr.echoturtle.notification.application.NotificationPreferenceView;
import kr.echoturtle.notification.common.InvalidNotificationQueryParameterException;
import kr.echoturtle.notification.common.NotificationErrorCode;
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
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * UserNotificationPreferenceController + Alias 슬라이스 테스트.
 *
 * @since 2026-05-17
 */
@WebMvcTest({UserNotificationPreferenceController.class, UserNotificationPreferenceAliasController.class})
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailFactory.class,
        UserNotificationPreferenceControllerTest.ClockTestConfig.class})
@DisplayName("UserNotificationPreferenceController 슬라이스 테스트")
class UserNotificationPreferenceControllerTest {

    @TestConfiguration
    static class ClockTestConfig {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private NotificationPreferenceService notificationPreferenceService;

    private static final UUID USER_ID = UUID.randomUUID();

    private static UserAuthentication userAuth() {
        return new UserAuthentication(new UserPrincipal(USER_ID, "USER", "ACTIVE", null));
    }

    private static NotificationPreferenceView defaultView() {
        return new NotificationPreferenceView(
                UUID.randomUUID(), USER_ID,
                true, true, true, true, false, true,
                OffsetDateTime.now(ZoneOffset.UTC)
        );
    }

    @BeforeEach
    void resetMocks() {
        Mockito.reset(this.notificationPreferenceService);
    }

    @Nested
    @DisplayName("GET /api/v1/users/me/notification-preferences")
    class GetPreference {

        @Test
        @DisplayName("Happy: 유효한 요청이면 200 OK + 환경설정을 반환한다")
        void get_validRequest_returns200() throws Exception {
            // given
            given(notificationPreferenceService.getOrCreate(USER_ID)).willReturn(defaultView());

            // when & then
            mockMvc.perform(get("/api/v1/users/me/notification-preferences")
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidNotificationEnabled").value(true))
                    .andExpect(jsonPath("$.marketingEnabled").value(false));
        }

        @Test
        @DisplayName("Negative: 인증 없이 요청하면 4xx 를 반환한다")
        void get_unauthenticated_returnsAccessDenied() throws Exception {
            mockMvc.perform(get("/api/v1/users/me/notification-preferences"))
                    .andExpect(status().is4xxClientError());
        }
    }

    @Nested
    @DisplayName("PATCH /api/v1/users/me/notification-preferences (canonical)")
    class CanonicalPatch {

        @Test
        @DisplayName("Happy: 유효한 PATCH 요청이면 200 OK + 변경된 환경설정을 반환한다")
        void canonical_patch_validRequest_returns200() throws Exception {
            // given
            given(notificationPreferenceService.buildCommand(any())).willReturn(
                    new NotificationPreferencePatchCommand(null, null, null, null, true, null));
            given(notificationPreferenceService.patch(any(), any())).willReturn(defaultView());

            final Map<String, Object> body = Map.of("fields", Map.of("marketingEnabled", true));

            // when & then
            mockMvc.perform(patch("/api/v1/users/me/notification-preferences")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth())))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Edge: 빈 fields 맵도 정상 처리된다")
        void canonical_patch_emptyFields_returns200() throws Exception {
            // given
            given(notificationPreferenceService.buildCommand(Collections.emptyMap())).willReturn(
                    new NotificationPreferencePatchCommand(null, null, null, null, null, null));
            given(notificationPreferenceService.patch(any(), any())).willReturn(defaultView());

            final Map<String, Object> body = Map.of("fields", Map.of());

            // when & then
            mockMvc.perform(patch("/api/v1/users/me/notification-preferences")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth())))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Negative: 서비스가 InvalidNotificationQueryParameterException 을 던지면 400 을 반환한다")
        void canonical_patch_invalidField_returns400() throws Exception {
            // given
            given(notificationPreferenceService.buildCommand(any()))
                    .willThrow(new InvalidNotificationQueryParameterException(
                            NotificationErrorCode.NOTIF_009, "지원하지 않는 필드"));

            final Map<String, Object> body = Map.of("fields", Map.of("unknownField", true));

            // when & then
            mockMvc.perform(patch("/api/v1/users/me/notification-preferences")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth())))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("PATCH /api/v1/users/me/notifications (deprecated alias)")
    class AliasPatch {

        @Test
        @DisplayName("Happy: alias PATCH 응답에 Deprecation/Sunset/Link 헤더가 포함된다")
        void alias_patch_returns200WithDeprecationHeaders() throws Exception {
            // given
            given(notificationPreferenceService.buildCommand(any())).willReturn(
                    new NotificationPreferencePatchCommand(null, null, null, null, false, null));
            given(notificationPreferenceService.patch(any(), any())).willReturn(defaultView());

            final Map<String, Object> body = Map.of("fields", Map.of("marketingEnabled", false));

            // when & then
            mockMvc.perform(patch("/api/v1/users/me/notifications")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Deprecation", "true"))
                    .andExpect(header().string("Sunset", UserNotificationPreferenceAliasController.SUNSET_DATE))
                    .andExpect(header().string("Link", UserNotificationPreferenceAliasController.SUCCESSOR_LINK));
        }

        @Test
        @DisplayName("Negative: 인증 없이 alias PATCH 요청하면 4xx 를 반환한다")
        void alias_patch_unauthenticated_returnsAccessDenied() throws Exception {
            final Map<String, Object> body = Map.of("fields", Map.of("marketingEnabled", false));

            mockMvc.perform(patch("/api/v1/users/me/notifications")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(body)))
                    .andExpect(status().is4xxClientError());
        }
    }
}
