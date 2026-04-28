package kr.echoturtle.monolithicapp.notification.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.notification.application.dto.NotificationPreferenceView;
import kr.echoturtle.monolithicapp.notification.application.service.NotificationPreferenceService;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link UserNotificationPreferenceController} Web 레이어 Slice 테스트.
 *
 * <p>PATCH 요청 본문 검증 케이스를 중심으로 검증한다.
 * GuestSessionFilter·JwtAuthFilter를 excludeFilters로 제외하고
 * 서비스는 {@link MockitoBean}으로 대체한다.</p>
 *
 * @since 2026-04-28
 */
@WebMvcTest(
        controllers = UserNotificationPreferenceController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class})
class UserNotificationPreferenceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationPreferenceService notificationPreferenceService;

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UserPrincipal PRINCIPAL = new UserPrincipal(USER_ID, "USER", "ACTIVE", null);
    private static final NotificationPreferenceView DEFAULT_VIEW = new NotificationPreferenceView(
            true, true, true, false, OffsetDateTime.parse("2026-04-28T00:00:00Z"));

    private static UsernamePasswordAuthenticationToken principalAuth() {
        return new UsernamePasswordAuthenticationToken(
                PRINCIPAL,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @Nested
    @DisplayName("PATCH /api/v1/users/me/notification-preferences — 검증 실패")
    class PatchValidation {

        @Test
        @DisplayName("알 수 없는 키를 포함한 body이면 400을 반환한다")
        void 알_수_없는_키를_포함한_body이면_400을_반환한다() throws Exception {
            // Given
            final String body = "{\"unknownKey\": true}";

            // When & Then
            mockMvc.perform(patch("/api/v1/users/me/notification-preferences")
                            .with(authentication(principalAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("null 값을 포함한 body이면 400을 반환한다")
        void null_값을_포함한_body이면_400을_반환한다() throws Exception {
            // Given
            final String body = "{\"raidStartEnabled\": null}";

            // When & Then
            mockMvc.perform(patch("/api/v1/users/me/notification-preferences")
                            .with(authentication(principalAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("non-boolean 값을 포함한 body이면 400을 반환한다")
        void non_boolean_값을_포함한_body이면_400을_반환한다() throws Exception {
            // Given
            final String body = "{\"raidStartEnabled\": \"yes\"}";

            // When & Then
            mockMvc.perform(patch("/api/v1/users/me/notification-preferences")
                            .with(authentication(principalAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("빈 body {}이면 400을 반환한다")
        void 빈_body이면_400을_반환한다() throws Exception {
            // Given
            final String body = "{}";

            // When & Then
            mockMvc.perform(patch("/api/v1/users/me/notification-preferences")
                            .with(authentication(principalAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("PATCH /api/v1/users/me/notification-preferences — 정상 처리")
    class PatchHappyPath {

        @Test
        @DisplayName("유효한 단일 필드를 포함한 body이면 200을 반환한다")
        void 유효한_단일_필드를_포함한_body이면_200을_반환한다() throws Exception {
            // Given
            given(notificationPreferenceService.patch(any(UUID.class), any()))
                    .willReturn(DEFAULT_VIEW);
            final String body = "{\"webPushEnabled\": true}";

            // When & Then
            mockMvc.perform(patch("/api/v1/users/me/notification-preferences")
                            .with(authentication(principalAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk());
        }
    }
}
