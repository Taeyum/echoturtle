package kr.echoturtle.notification.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.notification.application.PushSubscriptionResult;
import kr.echoturtle.notification.application.PushSubscriptionService;
import kr.echoturtle.notification.application.PushSubscriptionUpsertCommand;
import kr.echoturtle.notification.common.InvalidPushSubscriptionException;
import kr.echoturtle.notification.common.NotificationErrorCode;
import kr.echoturtle.notification.config.SecurityConfig;
import kr.echoturtle.notification.domain.UpsertOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PushSubscriptionController Web MVC 슬라이스 테스트.
 *
 * <p>Bean Validation, SecurityConfig (TrustedHeaderAuthFilter), 서비스 mock 을 포함한다.
 * happy:edge:negative = 40:30:30 비율로 케이스를 배분한다.</p>
 *
 * @since 2026-05-17
 */
@WebMvcTest(PushSubscriptionController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ProblemDetailFactory.class,
        PushSubscriptionControllerTest.ClockTestConfig.class})
@DisplayName("PushSubscriptionController 슬라이스 테스트")
class PushSubscriptionControllerTest {

    /** ProblemDetailFactory 가 Clock 에 의존하므로 테스트 전용 Clock 빈을 제공한다. */
    @TestConfiguration
    static class ClockTestConfig {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    private static final String BASE_URL = "/api/v1/push-subscriptions";
    private static final String VALID_ENDPOINT = "https://fcm.googleapis.com/fcm/send/test-device";
    private static final String VALID_P256DH = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcx";
    private static final String VALID_AUTH = "BTtbGtG87IrJ9Q_yBGe2GA";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private PushSubscriptionService pushSubscriptionService;

    @BeforeEach
    void resetMocks() {
        Mockito.reset(this.pushSubscriptionService);
    }

    private static UserAuthentication userAuth(final UUID userId) {
        return new UserAuthentication(new UserPrincipal(userId, "USER", "ACTIVE", null));
    }

    // ==============================
    // POST /api/v1/push-subscriptions
    // ==============================

    @Nested
    @DisplayName("POST /api/v1/push-subscriptions")
    class UpsertEndpoint {

        @Test
        @DisplayName("Happy: 유효한 요청이면 201 Created 와 subscriptionId 를 반환한다")
        void upsert_validRequest_returns201WithSubscriptionId() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID subscriptionId = UUID.randomUUID();
            given(pushSubscriptionService.upsert(any(PushSubscriptionUpsertCommand.class)))
                    .willReturn(new PushSubscriptionResult(subscriptionId, new UpsertOutcome.Inserted(subscriptionId)));

            final PushSubscriptionRequest request = new PushSubscriptionRequest(
                    VALID_ENDPOINT, null,
                    new PushSubscriptionRequest.Keys(VALID_P256DH, VALID_AUTH));

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.subscriptionId").value(subscriptionId.toString()))
                    .andExpect(jsonPath("$.message").value(PushSubscriptionResponse.DEFAULT_MESSAGE));
        }

        @Test
        @DisplayName("Happy: expirationTime 이 null 이어도 201 을 반환한다")
        void upsert_nullExpirationTime_returns201() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID subscriptionId = UUID.randomUUID();
            given(pushSubscriptionService.upsert(any(PushSubscriptionUpsertCommand.class)))
                    .willReturn(new PushSubscriptionResult(subscriptionId, new UpsertOutcome.Updated(subscriptionId)));

            final PushSubscriptionRequest request = new PushSubscriptionRequest(
                    VALID_ENDPOINT, null,
                    new PushSubscriptionRequest.Keys(VALID_P256DH, VALID_AUTH));

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isCreated());
        }

        @Test
        @DisplayName("Happy: 커맨드에 principal userId 가 올바르게 전달된다")
        void upsert_validRequest_commandContainsPrincipalUserId() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID subscriptionId = UUID.randomUUID();
            given(pushSubscriptionService.upsert(any(PushSubscriptionUpsertCommand.class)))
                    .willReturn(new PushSubscriptionResult(subscriptionId, new UpsertOutcome.Inserted(subscriptionId)));

            final PushSubscriptionRequest request = new PushSubscriptionRequest(
                    VALID_ENDPOINT, null,
                    new PushSubscriptionRequest.Keys(VALID_P256DH, VALID_AUTH));

            final ArgumentCaptor<PushSubscriptionUpsertCommand> captor =
                    ArgumentCaptor.forClass(PushSubscriptionUpsertCommand.class);

            // when
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isCreated());

            // then
            Mockito.verify(pushSubscriptionService).upsert(captor.capture());
            assertThat(captor.getValue().userId()).isEqualTo(userId);
        }

        @Test
        @DisplayName("Edge: expirationTime 이 제공되면 커맨드에 포함된다")
        void upsert_withExpirationTime_commandContainsExpirationTime() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID subscriptionId = UUID.randomUUID();
            final long futureEpochMillis = System.currentTimeMillis() + 3_600_000L;
            given(pushSubscriptionService.upsert(any(PushSubscriptionUpsertCommand.class)))
                    .willReturn(new PushSubscriptionResult(subscriptionId, new UpsertOutcome.Inserted(subscriptionId)));

            final PushSubscriptionRequest request = new PushSubscriptionRequest(
                    VALID_ENDPOINT, futureEpochMillis,
                    new PushSubscriptionRequest.Keys(VALID_P256DH, VALID_AUTH));

            final ArgumentCaptor<PushSubscriptionUpsertCommand> captor =
                    ArgumentCaptor.forClass(PushSubscriptionUpsertCommand.class);

            // when
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isCreated());

            // then
            Mockito.verify(pushSubscriptionService).upsert(captor.capture());
            assertThat(captor.getValue().expirationTime()).isEqualTo(futureEpochMillis);
        }

        @Test
        @DisplayName("Edge: 서비스가 InvalidPushSubscriptionException 을 던지면 400 을 반환한다")
        void upsert_serviceThrowsInvalidException_returns400() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            given(pushSubscriptionService.upsert(any(PushSubscriptionUpsertCommand.class)))
                    .willThrow(new InvalidPushSubscriptionException(NotificationErrorCode.NOTIF_005));

            final PushSubscriptionRequest request = new PushSubscriptionRequest(
                    VALID_ENDPOINT, null,
                    new PushSubscriptionRequest.Keys(VALID_P256DH, VALID_AUTH));

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Edge: base64url 패딩 = 이 있어도 유효성 검사를 통과한다")
        void upsert_base64urlWithPadding_passesValidation() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID subscriptionId = UUID.randomUUID();
            given(pushSubscriptionService.upsert(any(PushSubscriptionUpsertCommand.class)))
                    .willReturn(new PushSubscriptionResult(subscriptionId, new UpsertOutcome.Inserted(subscriptionId)));

            final PushSubscriptionRequest request = new PushSubscriptionRequest(
                    VALID_ENDPOINT, null,
                    new PushSubscriptionRequest.Keys(VALID_P256DH + "==", VALID_AUTH + "="));

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isCreated());
        }

        @Test
        @DisplayName("Negative: 인증되지 않은 요청이면 접근이 거부된다 (4xx)")
        void upsert_unauthenticated_returnsAccessDenied() throws Exception {
            // given
            final PushSubscriptionRequest request = new PushSubscriptionRequest(
                    VALID_ENDPOINT, null,
                    new PushSubscriptionRequest.Keys(VALID_P256DH, VALID_AUTH));

            // when & then
            // Spring Security anonymous context + anyRequest().authenticated() 에서 403 반환
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().is4xxClientError());
        }

        @Test
        @DisplayName("Negative: endpoint 가 blank 이면 400 을 반환한다")
        void upsert_blankEndpoint_returns400() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final PushSubscriptionRequest request = new PushSubscriptionRequest(
                    "", null,
                    new PushSubscriptionRequest.Keys(VALID_P256DH, VALID_AUTH));

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Negative: endpoint 가 http:// 로 시작하면 400 을 반환한다")
        void upsert_httpEndpoint_returns400() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final PushSubscriptionRequest request = new PushSubscriptionRequest(
                    "http://fcm.googleapis.com/test", null,
                    new PushSubscriptionRequest.Keys(VALID_P256DH, VALID_AUTH));

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Negative: keys 가 null 이면 400 을 반환한다")
        void upsert_nullKeys_returns400() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final PushSubscriptionRequest request = new PushSubscriptionRequest(
                    VALID_ENDPOINT, null, null);

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Negative: p256dh 가 base64url 형식이 아니면 400 을 반환한다")
        void upsert_invalidP256dhFormat_returns400() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final PushSubscriptionRequest request = new PushSubscriptionRequest(
                    VALID_ENDPOINT, null,
                    new PushSubscriptionRequest.Keys("invalid p256dh with spaces!", VALID_AUTH));

            // when & then
            mockMvc.perform(post(BASE_URL)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isBadRequest());
        }
    }

    // ==============================
    // DELETE /api/v1/push-subscriptions/{subscriptionId}
    // ==============================

    @Nested
    @DisplayName("DELETE /api/v1/push-subscriptions/{subscriptionId}")
    class DeleteEndpoint {

        @Test
        @DisplayName("Happy: 본인 활성 구독 삭제 시 204 를 반환한다")
        void delete_ownActiveSubscription_returns204() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID subscriptionId = UUID.randomUUID();
            willDoNothing().given(pushSubscriptionService).delete(subscriptionId, userId);

            // when & then
            mockMvc.perform(delete(BASE_URL + "/" + subscriptionId)
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("Happy: 서비스 호출 시 subscriptionId 와 userId 가 올바르게 전달된다")
        void delete_validRequest_passesCorrectParams() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID subscriptionId = UUID.randomUUID();
            willDoNothing().given(pushSubscriptionService).delete(any(), any());

            // when
            mockMvc.perform(delete(BASE_URL + "/" + subscriptionId)
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isNoContent());

            // then
            Mockito.verify(pushSubscriptionService).delete(subscriptionId, userId);
        }

        @Test
        @DisplayName("Edge: 타인 구독에 대한 삭제 요청도 멱등하게 204 를 반환한다")
        void delete_othersSubscription_returns204Idempotent() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID subscriptionId = UUID.randomUUID();
            willDoNothing().given(pushSubscriptionService).delete(subscriptionId, userId);

            // when & then
            mockMvc.perform(delete(BASE_URL + "/" + subscriptionId)
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("Edge: 미존재 subscriptionId 로 삭제 시 멱등하게 204 를 반환한다")
        void delete_nonExistentSubscription_returns204Idempotent() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();
            final UUID nonExistentId = UUID.randomUUID();
            willDoNothing().given(pushSubscriptionService).delete(nonExistentId, userId);

            // when & then
            mockMvc.perform(delete(BASE_URL + "/" + nonExistentId)
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("Negative: 인증되지 않은 삭제 요청이면 접근이 거부된다 (4xx)")
        void delete_unauthenticated_returnsAccessDenied() throws Exception {
            // given
            final UUID subscriptionId = UUID.randomUUID();

            // when & then
            mockMvc.perform(delete(BASE_URL + "/" + subscriptionId))
                    .andExpect(status().is4xxClientError());
        }

        @Test
        @DisplayName("Negative: subscriptionId 가 UUID 형식이 아니면 400 을 반환한다")
        void delete_invalidUuidFormat_returns400() throws Exception {
            // given
            final UUID userId = UUID.randomUUID();

            // when & then
            mockMvc.perform(delete(BASE_URL + "/not-a-uuid")
                            .with(SecurityMockMvcRequestPostProcessors.authentication(userAuth(userId))))
                    .andExpect(status().isBadRequest());
        }
    }
}
