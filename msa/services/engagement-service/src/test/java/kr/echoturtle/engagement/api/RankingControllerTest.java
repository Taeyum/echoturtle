package kr.echoturtle.engagement.api;

import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.dto.CumulativeRankingResponse;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.CumulativeRankingService;
import kr.echoturtle.engagement.config.SecurityConfig;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.util.Collections;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RankingController 슬라이스 테스트.
 *
 * <p>Happy 4 / Edge 3 / Negative 3 = 10 케이스 구성.</p>
 *
 * @since 2026-05-17
 */
@WebMvcTest(RankingController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        RankingControllerTest.ClockConfig.class})
@DisplayName("RankingController 슬라이스 테스트")
class RankingControllerTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CumulativeRankingService cumulativeRankingService;

    @BeforeEach
    void resetMocks() {
        Mockito.reset(cumulativeRankingService);
    }

    private static CumulativeRankingResponse.Result emptyResult() {
        return new CumulativeRankingResponse.Result(Collections.emptyList(), null);
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("GET /rankings/cumulative 비인증 → 200 + 빈 top 반환 (permitAll)")
        void getCumulativeRanking_unauthenticated_returns200() throws Exception {
            when(cumulativeRankingService.top(anyInt(), isNull()))
                    .thenReturn(emptyResult());

            mockMvc.perform(get("/api/v1/rankings/cumulative"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.top").isArray())
                    .andExpect(jsonPath("$.me").doesNotExist());
        }

        @Test
        @DisplayName("GET /rankings/cumulative?top=3 인증 → 200 + me 포함")
        void getCumulativeRanking_authenticated_top3_returns200() throws Exception {
            final UserAuthentication auth = new UserAuthentication(
                    new UserPrincipal(UUID.randomUUID(), "USER", "ACTIVE", null));
            when(cumulativeRankingService.top(anyInt(), any()))
                    .thenReturn(new CumulativeRankingResponse.Result(Collections.emptyList(),
                            new CumulativeRankingResponse.RankingItem(
                                    UUID.randomUUID(), 5, 100, "testUser",
                                    java.time.Instant.now())));

            mockMvc.perform(get("/api/v1/rankings/cumulative")
                            .param("top", "3")
                            .with(authentication(auth)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.me.rank").value(5));
        }

        @Test
        @DisplayName("GET /rankings/cumulative 스냅샷 없음 → 200 + 빈 응답")
        void getCumulativeRanking_noSnapshot_returns200Empty() throws Exception {
            when(cumulativeRankingService.top(anyInt(), any()))
                    .thenReturn(emptyResult());

            mockMvc.perform(get("/api/v1/rankings/cumulative"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.top").isEmpty());
        }

        @Test
        @DisplayName("GET /rankings/cumulative 기본 top=10 적용")
        void getCumulativeRanking_defaultTop10() throws Exception {
            when(cumulativeRankingService.top(anyInt(), isNull()))
                    .thenReturn(emptyResult());

            mockMvc.perform(get("/api/v1/rankings/cumulative"))
                    .andExpect(status().isOk());

            Mockito.verify(cumulativeRankingService).top(10, null);
        }
    }

    // ─── Edge Case ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /rankings/cumulative?top=1 → 최솟값 허용")
        void topOne_allowed() throws Exception {
            when(cumulativeRankingService.top(anyInt(), any()))
                    .thenReturn(emptyResult());

            mockMvc.perform(get("/api/v1/rankings/cumulative")
                            .param("top", "1"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /rankings/cumulative?top=100 → 최댓값 허용")
        void top100_allowed() throws Exception {
            when(cumulativeRankingService.top(anyInt(), any()))
                    .thenReturn(emptyResult());

            mockMvc.perform(get("/api/v1/rankings/cumulative")
                            .param("top", "100"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /rankings/cumulative?top=101 → 422 INVALID_PARAMETER")
        void top101_returns422() throws Exception {
            mockMvc.perform(get("/api/v1/rankings/cumulative")
                            .param("top", "101"))
                    .andExpect(status().isUnprocessableEntity());
        }
    }

    // ─── Negative Case ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 실패 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /rankings/cumulative?top=0 → 422 INVALID_PARAMETER")
        void top0_returns422() throws Exception {
            mockMvc.perform(get("/api/v1/rankings/cumulative")
                            .param("top", "0"))
                    .andExpect(status().isUnprocessableEntity());
        }

        @Test
        @DisplayName("GET /rankings/cumulative?top=abc → 400")
        void topNonNumeric_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/rankings/cumulative")
                            .param("top", "abc"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("service 예외 → 500")
        void serviceThrows_returns500() throws Exception {
            when(cumulativeRankingService.top(anyInt(), any()))
                    .thenThrow(new RuntimeException("DB error"));

            mockMvc.perform(get("/api/v1/rankings/cumulative"))
                    .andExpect(status().isInternalServerError());
        }
    }
}
