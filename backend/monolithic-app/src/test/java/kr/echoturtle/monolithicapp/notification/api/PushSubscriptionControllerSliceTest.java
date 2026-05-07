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
import kr.echoturtle.monolithicapp.notification.api.dto.PushSubscriptionRequest;
import kr.echoturtle.monolithicapp.notification.api.dto.PushSubscriptionResponse;
import kr.echoturtle.monolithicapp.notification.application.dto.PushSubscriptionResult;
import kr.echoturtle.monolithicapp.notification.application.service.PushSubscriptionService;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link PushSubscriptionController} Web 레이어 Slice 테스트.
 *
 * <p>GuestSessionFilter · JwtAuthFilter 를 excludeFilters 로 제외하고
 * {@link GlobalExceptionHandler} 를 실제 빈으로 포함하여
 * {@code @Valid} 검증과 {@code @PreAuthorize} 차단을 함께 검증한다.
 * service 의존은 {@link MockitoBean} 으로 제공한다.</p>
 *
 * @since 2026-05-07
 */
@WebMvcTest(
        controllers = PushSubscriptionController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class})
class PushSubscriptionControllerSliceTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SUBSCRIPTION_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");

    private static final String VALID_ENDPOINT = "https://fcm.googleapis.com/fcm/send/abc123";
    private static final String VALID_P256DH = "AAABBBCCC";
    private static final String VALID_AUTH = "DDDEEEFFF";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PushSubscriptionService pushSubscriptionService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    // -----------------------------------------------------------------------
    // 인증 헬퍼
    // -----------------------------------------------------------------------

    private static RequestPostProcessor userAuth() {
        final UserPrincipal principal = new UserPrincipal(USER_ID, "USER", "ACTIVE", null);
        return authentication(new UserAuthentication(principal));
    }

    private String validRequestBody() {
        return """
                {
                  "endpoint": "%s",
                  "expirationTime": null,
                  "keys": {
                    "p256dh": "%s",
                    "auth": "%s"
                  }
                }
                """.formatted(VALID_ENDPOINT, VALID_P256DH, VALID_AUTH);
    }

    // =========================================================================
    // POST /api/v1/push-subscriptions
    // =========================================================================

    @Nested
    @DisplayName("POST /api/v1/push-subscriptions")
    class Register {

        @Test
        @DisplayName("정상 요청 시 200 OK 와 subscriptionId 를 반환한다")
        void register_validRequest_returns200() throws Exception {
            // Given
            given(pushSubscriptionService.upsert(any()))
                    .willReturn(PushSubscriptionResult.of(SUBSCRIPTION_ID));

            // When / Then
            mockMvc.perform(post("/api/v1/push-subscriptions")
                            .with(userAuth())
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(validRequestBody()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.subscriptionId").value(SUBSCRIPTION_ID.toString()))
                    .andExpect(jsonPath("$.message").value("구독 정보가 저장되었습니다."));
        }

        @Test
        @DisplayName("endpoint 가 누락되면 400 Bad Request 를 반환한다")
        void register_missingEndpoint_returns400() throws Exception {
            final String body = """
                    {
                      "expirationTime": null,
                      "keys": { "p256dh": "%s", "auth": "%s" }
                    }
                    """.formatted(VALID_P256DH, VALID_AUTH);

            mockMvc.perform(post("/api/v1/push-subscriptions")
                            .with(userAuth())
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("endpoint 가 http:// 로 시작하면 400 Bad Request 를 반환한다")
        void register_httpEndpoint_returns400() throws Exception {
            final String body = """
                    {
                      "endpoint": "http://fcm.googleapis.com/send",
                      "expirationTime": null,
                      "keys": { "p256dh": "%s", "auth": "%s" }
                    }
                    """.formatted(VALID_P256DH, VALID_AUTH);

            mockMvc.perform(post("/api/v1/push-subscriptions")
                            .with(userAuth())
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("keys 가 누락되면 400 Bad Request 를 반환한다")
        void register_missingKeys_returns400() throws Exception {
            final String body = """
                    {
                      "endpoint": "%s",
                      "expirationTime": null
                    }
                    """.formatted(VALID_ENDPOINT);

            mockMvc.perform(post("/api/v1/push-subscriptions")
                            .with(userAuth())
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("p256dh 가 base64url 패턴을 위반하면 400 Bad Request 를 반환한다")
        void register_invalidP256dh_returns400() throws Exception {
            final String body = """
                    {
                      "endpoint": "%s",
                      "expirationTime": null,
                      "keys": { "p256dh": "!invalid!", "auth": "%s" }
                    }
                    """.formatted(VALID_ENDPOINT, VALID_AUTH);

            mockMvc.perform(post("/api/v1/push-subscriptions")
                            .with(userAuth())
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("미인증 요청 시 401 Unauthorized 를 반환한다")
        void register_unauthenticated_returns401() throws Exception {
            mockMvc.perform(post("/api/v1/push-subscriptions")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(validRequestBody()))
                    .andExpect(status().isUnauthorized());
        }
    }

    // =========================================================================
    // DELETE /api/v1/push-subscriptions/{subscriptionId}
    // =========================================================================

    @Nested
    @DisplayName("DELETE /api/v1/push-subscriptions/{subscriptionId}")
    class Unregister {

        @Test
        @DisplayName("정상 요청 시 204 No Content 를 반환한다")
        void unregister_validRequest_returns204() throws Exception {
            // Given
            willDoNothing().given(pushSubscriptionService).delete(any(), any());

            // When / Then
            mockMvc.perform(delete("/api/v1/push-subscriptions/{id}", SUBSCRIPTION_ID)
                            .with(userAuth())
                            .with(csrf()))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("미존재 구독이어도 204 No Content 를 반환한다 (멱등)")
        void unregister_nonExistent_returns204() throws Exception {
            // Given — service 는 멱등하게 void 반환
            willDoNothing().given(pushSubscriptionService).delete(any(), any());

            // When / Then
            mockMvc.perform(delete("/api/v1/push-subscriptions/{id}", UUID.randomUUID())
                            .with(userAuth())
                            .with(csrf()))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("미인증 요청 시 401 Unauthorized 를 반환한다")
        void unregister_unauthenticated_returns401() throws Exception {
            mockMvc.perform(delete("/api/v1/push-subscriptions/{id}", SUBSCRIPTION_ID)
                            .with(csrf()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("잘못된 UUID 형식이면 400 ProblemDetail 을 반환한다")
        void unregister_invalidUuidFormat_returns400() throws Exception {
            mockMvc.perform(delete("/api/v1/push-subscriptions/not-a-uuid")
                            .with(userAuth())
                            .with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        }
    }
}
