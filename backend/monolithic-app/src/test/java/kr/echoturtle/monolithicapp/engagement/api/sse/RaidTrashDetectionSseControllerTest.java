package kr.echoturtle.monolithicapp.engagement.api.sse;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.engagement.application.port.in.SubscribeRaidTrashStreamUseCase;
import kr.echoturtle.monolithicapp.engagement.application.port.out.SseTicketStorePort;
import kr.echoturtle.monolithicapp.engagement.application.port.out.SseTicketStorePort.TicketPayload;
import kr.echoturtle.monolithicapp.engagement.application.sse.metrics.SseMetrics;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


/**
 * {@link RaidTrashDetectionSseController} Web 레이어 슬라이스 테스트.
 *
 * <p>GuestSessionFilter·JwtAuthFilter를 excludeFilters로 제외하고
 * permitAll endpoint이므로 인증 없이 진입 가능한지 검증한다.
 * {@link SseTicketStorePort}와 {@link SubscribeRaidTrashStreamUseCase}를
 * {@link MockitoBean}으로 대체하여 Web 레이어만 격리한다.</p>
 *
 * @since 2026-05
 */
@WebMvcTest(
        controllers = RaidTrashDetectionSseController.class,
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
        RaidTrashDetectionSseControllerTest.PermitAllTestSecurityConfig.class
})
class RaidTrashDetectionSseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SubscribeRaidTrashStreamUseCase subscribeUseCase;

    @MockitoBean
    private SseTicketStorePort ticketStore;

    @MockitoBean
    private SseMetrics sseMetrics;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    @BeforeEach
    void resetMocks() {
        reset(this.subscribeUseCase, this.ticketStore, this.sseMetrics);
    }

    /**
     * anyRequest().permitAll() 로 설정하여 Authorization 헤더 없이도 진입 가능한 테스트 전용 SecurityFilterChain.
     *
     * @since 2026-05
     */
    @TestConfiguration
    static class PermitAllTestSecurityConfig {

        /**
         * CSRF 비활성화 + anyRequest().permitAll() 테스트 전용 SecurityFilterChain을 생성한다.
         *
         * @param http HttpSecurity 빌더
         * @return SecurityFilterChain
         * @throws Exception 설정 중 예외
         * @since 2026-05
         */
        @Bean
        SecurityFilterChain testSecurityFilterChain(final HttpSecurity http) throws Exception {
            final AuthenticationEntryPoint entryPoint = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
            http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint))
                    .authorizeHttpRequests(registry -> registry.anyRequest().permitAll());
            return http.build();
        }
    }

    // =========================================================================
    // Happy Path (40%)
    // =========================================================================

    @Nested
    @DisplayName("Happy Path — 정상 구독")
    class HappyPath {

        @Test
        @DisplayName("유효한 ticket으로 요청 시 async가 시작되고 X-Accel-Buffering 헤더가 포함된다")
        void subscribe_validTicket_asyncStartedWithXAccelBuffering() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final TicketPayload payload = new TicketPayload(userId, raidId);
            final SseEmitter emitter = new SseEmitter(Long.MAX_VALUE);
            when(ticketStore.consume("valid-ticket")).thenReturn(Optional.of(payload));
            when(subscribeUseCase.subscribe(eq(userId), eq(raidId), isNull()))
                    .thenReturn(emitter);

            final var mvcResult = mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId)
                            .queryParam("ticket", "valid-ticket")
                            .accept(MediaType.TEXT_EVENT_STREAM))
                    .andExpect(request().asyncStarted())
                    .andReturn();

            emitter.complete();

            mockMvc.perform(asyncDispatch(mvcResult))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-Accel-Buffering", "no"));
            verify(sseMetrics).incrementTicketsConsumed();
        }

        @Test
        @DisplayName("subscribe 호출 시 UseCase에 userId, raidId, null lastEventId가 올바르게 전달된다")
        void subscribe_passesCorrectArgsToUseCase() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final TicketPayload payload = new TicketPayload(userId, raidId);
            when(ticketStore.consume("some-ticket")).thenReturn(Optional.of(payload));
            when(subscribeUseCase.subscribe(any(), any(), any())).thenReturn(new SseEmitter(Long.MAX_VALUE));

            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId)
                            .queryParam("ticket", "some-ticket")
                            .accept(MediaType.TEXT_EVENT_STREAM))
                    .andExpect(request().asyncStarted());

            verify(subscribeUseCase).subscribe(userId, raidId, null);
        }

        @Test
        @DisplayName("lastEventId query param이 있으면 UseCase에 해당 값이 전달된다")
        void subscribe_lastEventIdQueryParam_passedToUseCase() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final TicketPayload payload = new TicketPayload(userId, raidId);
            when(ticketStore.consume("ticket")).thenReturn(Optional.of(payload));
            when(subscribeUseCase.subscribe(any(), any(), any())).thenReturn(new SseEmitter(Long.MAX_VALUE));

            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId)
                            .queryParam("ticket", "ticket")
                            .queryParam("lastEventId", "det-100")
                            .accept(MediaType.TEXT_EVENT_STREAM))
                    .andExpect(request().asyncStarted());

            verify(subscribeUseCase).subscribe(userId, raidId, "det-100");
        }

        @Test
        @DisplayName("Authorization 헤더 없이도 permitAll로 200 응답이 반환된다")
        void subscribe_noAuthorizationHeader_allowedByPermitAll() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final TicketPayload payload = new TicketPayload(userId, raidId);
            when(ticketStore.consume("ticket")).thenReturn(Optional.of(payload));
            when(subscribeUseCase.subscribe(any(), any(), any())).thenReturn(new SseEmitter(Long.MAX_VALUE));

            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId)
                            .queryParam("ticket", "ticket")
                            .accept(MediaType.TEXT_EVENT_STREAM))
                    // Authorization 헤더 없이도 async 시작 (401 없음)
                    .andExpect(request().asyncStarted());
        }
    }

    // =========================================================================
    // Edge Case (30%)
    // =========================================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("Last-Event-ID 헤더만 있으면 해당 값이 UseCase에 전달된다")
        void subscribe_lastEventIdHeader_passedToUseCase() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final TicketPayload payload = new TicketPayload(userId, raidId);
            when(ticketStore.consume("ticket")).thenReturn(Optional.of(payload));
            when(subscribeUseCase.subscribe(any(), any(), any())).thenReturn(new SseEmitter(Long.MAX_VALUE));

            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId)
                            .queryParam("ticket", "ticket")
                            .header("Last-Event-ID", "det-200")
                            .accept(MediaType.TEXT_EVENT_STREAM))
                    .andExpect(request().asyncStarted());

            verify(subscribeUseCase).subscribe(userId, raidId, "det-200");
        }

        @Test
        @DisplayName("query param과 Last-Event-ID 헤더 모두 있으면 query param이 우선한다")
        void subscribe_bothLastEventId_queryParamTakesPrecedence() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final TicketPayload payload = new TicketPayload(userId, raidId);
            when(ticketStore.consume("ticket")).thenReturn(Optional.of(payload));
            when(subscribeUseCase.subscribe(any(), any(), any())).thenReturn(new SseEmitter(Long.MAX_VALUE));

            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId)
                            .queryParam("ticket", "ticket")
                            .queryParam("lastEventId", "query-100")
                            .header("Last-Event-ID", "header-200")
                            .accept(MediaType.TEXT_EVENT_STREAM))
                    .andExpect(request().asyncStarted());

            verify(subscribeUseCase).subscribe(userId, raidId, "query-100");
        }

        @Test
        @DisplayName("ticket query param이 없으면 400을 반환한다")
        void subscribe_missingTicketParam_returns400() throws Exception {
            final UUID raidId = UUID.randomUUID();

            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId)
                            .accept(MediaType.TEXT_EVENT_STREAM))
                    .andExpect(status().isBadRequest());
        }
    }

    // =========================================================================
    // Negative Test (30%)
    // =========================================================================

    @Nested
    @DisplayName("Negative Test — ticket 검증 실패")
    class NegativeTest {

        @Test
        @DisplayName("ticket consume이 empty를 반환하면 INVALID_SSE_TICKET으로 403을 반환한다")
        void subscribe_consumeReturnsEmpty_returns403() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(ticketStore.consume("bad-ticket")).thenReturn(Optional.empty());

            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId)
                            .queryParam("ticket", "bad-ticket")
                            .accept(MediaType.TEXT_EVENT_STREAM))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("path raidId와 ticket payload raidId가 다르면 403을 반환한다")
        void subscribe_raidIdMismatch_returns403() throws Exception {
            final UUID pathRaidId = UUID.randomUUID();
            final UUID payloadRaidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final TicketPayload payload = new TicketPayload(userId, payloadRaidId);
            when(ticketStore.consume("ticket")).thenReturn(Optional.of(payload));

            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", pathRaidId)
                            .queryParam("ticket", "ticket")
                            .accept(MediaType.TEXT_EVENT_STREAM))
                    .andExpect(status().isForbidden());
            verify(sseMetrics).incrementTicketsConsumed();
        }

        @Test
        @DisplayName("UseCase에서 RAID_ACCESS_DENIED BusinessException 발생 시 403을 반환한다")
        void subscribe_useCaseThrowsAccessDenied_returns403() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final UUID userId = UUID.randomUUID();
            final TicketPayload payload = new TicketPayload(userId, raidId);
            when(ticketStore.consume("ticket")).thenReturn(Optional.of(payload));
            doThrow(new BusinessException(EngagementErrorCode.RAID_ACCESS_DENIED))
                    .when(subscribeUseCase).subscribe(any(), any(), any());

            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId)
                            .queryParam("ticket", "ticket")
                            .accept(MediaType.TEXT_EVENT_STREAM))
                    .andExpect(status().isForbidden());
        }
    }
}
