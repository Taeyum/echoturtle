package kr.echoturtle.monolithicapp.common.security;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kr.echoturtle.monolithicapp.auth.application.GuestSessionService;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyConfig;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenIssuer;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenValidator;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.web.CorrelationIdFilter;
import kr.echoturtle.monolithicapp.engagement.api.sse.RaidTrashDetectionSseController;
import kr.echoturtle.monolithicapp.engagement.application.port.in.SubscribeRaidTrashStreamUseCase;
import kr.echoturtle.monolithicapp.engagement.application.port.out.SseTicketStorePort;
import kr.echoturtle.monolithicapp.engagement.application.port.out.SseTicketStorePort.TicketPayload;
import kr.echoturtle.monolithicapp.engagement.application.sse.metrics.SseMetrics;
import kr.echoturtle.monolithicapp.user.application.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 실제 {@link SecurityConfig} 기준 SSE stream endpoint permitAll 계약을 검증한다.
 *
 * <p>EventSource는 ticket을 query string으로 전달하므로 Security matcher가 query string 포함 요청을
 * 인증 없이 통과시켜야 한다.</p>
 *
 * @since 2026-05
 */
@WebMvcTest(controllers = RaidTrashDetectionSseController.class)
@Import({
        SecurityConfig.class,
        TrustedHeaderStrippingFilter.class,
        FetchMetadataCsrfFilter.class,
        GuestSessionFilter.class,
        JwtAuthFilter.class,
        JwtTokenValidator.class,
        JwtKeyConfig.class,
        JwtTokenIssuer.class,
        CommonAuthenticationEntryPoint.class,
        CommonAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        ProblemDetailFactory.class,
        CorrelationIdFilter.class,
        ClockConfig.class,
        SimpleMeterRegistry.class
})
class RaidTrashStreamSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SubscribeRaidTrashStreamUseCase subscribeUseCase;

    @MockitoBean
    private SseTicketStorePort ticketStore;

    @MockitoBean
    private SseMetrics sseMetrics;

    @MockitoBean
    private GuestSessionService guestSessionService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    @Test
    @DisplayName("ticket query string이 있어도 Authorization 없이 SSE endpoint가 permitAll로 통과한다")
    void subscribe_withTicketQuery_noAuthorization_permitAll() throws Exception {
        final UUID raidId = UUID.randomUUID();
        final UUID userId = UUID.randomUUID();
        final SseEmitter emitter = new SseEmitter(Long.MAX_VALUE);
        given(this.ticketStore.consume("valid-ticket"))
                .willReturn(Optional.of(new TicketPayload(userId, raidId)));
        given(this.subscribeUseCase.subscribe(eq(userId), eq(raidId), isNull()))
                .willReturn(emitter);

        final var mvcResult = this.mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId)
                        .queryParam("ticket", "valid-ticket")
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();

        emitter.complete();

        this.mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Accel-Buffering", "no"));
    }

    @Test
    @DisplayName("유효하지 않은 ticket query string도 Security 401이 아니라 도메인 403으로 처리된다")
    void subscribe_invalidTicketQuery_returnsDomain403() throws Exception {
        final UUID raidId = UUID.randomUUID();
        given(this.ticketStore.consume("invalid-ticket")).willReturn(Optional.empty());

        this.mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stream", raidId)
                        .queryParam("ticket", "invalid-ticket")
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isForbidden());
    }
}
