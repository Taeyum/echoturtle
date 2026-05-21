package kr.echoturtle.monolithicapp.engagement.api;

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
import kr.echoturtle.monolithicapp.common.security.CommonAccessDeniedHandler;
import kr.echoturtle.monolithicapp.common.security.CommonAuthenticationEntryPoint;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.common.security.SecurityConfig;
import kr.echoturtle.monolithicapp.common.security.TrustedHeaderStrippingFilter;
import kr.echoturtle.monolithicapp.common.web.CorrelationIdFilter;
import kr.echoturtle.monolithicapp.engagement.application.RaidTrashSummaryQueryService;
import kr.echoturtle.monolithicapp.engagement.dto.RaidTrashSummaryResponse;
import kr.echoturtle.monolithicapp.user.application.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code GET /api/v1/raids/{raidId}/trash-summary} controller/security contract 테스트.
 *
 * <p>실제 {@link SecurityConfig}를 로드해 anonymous 접근 허용과 UUID path binding 계약을 함께 검증한다.</p>
 *
 * @since 2026-05-13
 */
@WebMvcTest(controllers = RaidTrashSummaryController.class)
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
@DisplayName("RaidTrashSummaryController contract test")
class RaidTrashSummaryControllerContractTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RaidTrashSummaryQueryService raidTrashSummaryQueryService;

    @MockitoBean
    private GuestSessionService guestSessionService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    @Test
    @DisplayName("anonymous GET 요청은 200과 trash summary JSON을 반환")
    void get_anonymous_returns200AndBody() throws Exception {
        final UUID raidId = UUID.randomUUID();
        given(this.raidTrashSummaryQueryService.getByRaidId(eq(raidId)))
                .willReturn(new RaidTrashSummaryResponse(
                        raidId,
                        List.of(
                                new RaidTrashSummaryResponse.Item("GLASS", 2),
                                new RaidTrashSummaryResponse.Item("METAL", 1)
                        )
                ));

        this.mockMvc.perform(get("/api/v1/raids/{raidId}/trash-summary", raidId)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].trashType").value("GLASS"))
                .andExpect(jsonPath("$.items[0].count").value(2))
                .andExpect(jsonPath("$.items[1].trashType").value("METAL"))
                .andExpect(jsonPath("$.items[1].count").value(1));
    }

    @Test
    @DisplayName("수거 기록이 없는 raidId도 200과 빈 items를 반환")
    void get_unknownRaid_returnsEmptyItems() throws Exception {
        final UUID raidId = UUID.randomUUID();
        given(this.raidTrashSummaryQueryService.getByRaidId(eq(raidId)))
                .willReturn(new RaidTrashSummaryResponse(raidId, List.of()));

        this.mockMvc.perform(get("/api/v1/raids/{raidId}/trash-summary", raidId)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    @DisplayName("잘못된 UUID path variable은 400을 반환")
    void get_invalidUuid_returns400() throws Exception {
        this.mockMvc.perform(get("/api/v1/raids/{raidId}/trash-summary", "not-a-uuid")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(this.raidTrashSummaryQueryService);
    }
}
