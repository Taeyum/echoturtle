package kr.echoturtle.engagement.api;

import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.CumulativeRankingService;
import kr.echoturtle.engagement.application.dto.CumulativeRankingResponse;
import kr.echoturtle.engagement.config.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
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
 * <p>공개 endpoint GET /api/v1/rankings/cumulative 의 정상·경계·오류 시나리오를 검증한다.</p>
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
    MockMvc mockMvc;

    @MockitoBean
    CumulativeRankingService rankingService;

    private static CumulativeRankingResponse emptyResponse() {
        return new CumulativeRankingResponse(LocalDate.of(2026, 5, 18), List.of(), null);
    }

    private static CumulativeRankingResponse responseWithEntries() {
        final UUID userId = UUID.randomUUID();
        final CumulativeRankingResponse.Entry entry =
                new CumulativeRankingResponse.Entry(userId, "테스트유저", null, 1, 500);
        return new CumulativeRankingResponse(LocalDate.of(2026, 5, 18), List.of(entry), null);
    }

    private static UserAuthentication userAuth(final UUID userId) {
        return new UserAuthentication(new UserPrincipal(userId, "USER", "ACTIVE", null));
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("GET /cumulative — 비인증 요청 시 200 반환 (공개 endpoint)")
        void cumulative_unauthenticated_returns200() throws Exception {
            when(rankingService.getCumulative(any(), anyInt(), isNull()))
                    .thenReturn(emptyResponse());

            mockMvc.perform(get("/api/v1/rankings/cumulative"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.entries").isArray())
                    .andExpect(jsonPath("$.myEntry").doesNotExist());
        }

        @Test
        @DisplayName("GET /cumulative?size=10 — size 파라미터 정상 처리 200")
        void cumulative_withSize10_returns200() throws Exception {
            when(rankingService.getCumulative(any(), anyInt(), any()))
                    .thenReturn(responseWithEntries());

            mockMvc.perform(get("/api/v1/rankings/cumulative").param("size", "10"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.entries[0].nickname").value("테스트유저"))
                    .andExpect(jsonPath("$.entries[0].rank").value(1));
        }

        @Test
        @DisplayName("GET /cumulative?snapshotDate=2026-05-18 — ISO DATE 파라미터 정상 처리 200")
        void cumulative_withSnapshotDate_returns200() throws Exception {
            when(rankingService.getCumulative(any(), anyInt(), any()))
                    .thenReturn(emptyResponse());

            mockMvc.perform(get("/api/v1/rankings/cumulative").param("snapshotDate", "2026-05-18"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /cumulative — 인증 사용자 요청 시 200 반환")
        void cumulative_authenticated_returns200() throws Exception {
            final UUID userId = UUID.randomUUID();
            final CumulativeRankingResponse.Entry myEntry =
                    new CumulativeRankingResponse.Entry(userId, "나", null, 5, 100);
            final CumulativeRankingResponse response =
                    new CumulativeRankingResponse(LocalDate.now(), List.of(), myEntry);
            when(rankingService.getCumulative(any(), anyInt(), any())).thenReturn(response);

            mockMvc.perform(get("/api/v1/rankings/cumulative")
                            .with(authentication(userAuth(userId))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.myEntry.rank").value(5));
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /cumulative?size=1 — 최소 size=1 허용 200")
        void cumulative_sizeOne_returns200() throws Exception {
            when(rankingService.getCumulative(any(), anyInt(), any()))
                    .thenReturn(emptyResponse());

            mockMvc.perform(get("/api/v1/rankings/cumulative").param("size", "1"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /cumulative?size=100 — 최대 size=100 허용 200")
        void cumulative_sizeHundred_returns200() throws Exception {
            when(rankingService.getCumulative(any(), anyInt(), any()))
                    .thenReturn(emptyResponse());

            mockMvc.perform(get("/api/v1/rankings/cumulative").param("size", "100"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /cumulative — size 기본값 20 적용 200")
        void cumulative_defaultSize_returns200() throws Exception {
            when(rankingService.getCumulative(any(), anyInt(), any()))
                    .thenReturn(emptyResponse());

            mockMvc.perform(get("/api/v1/rankings/cumulative"))
                    .andExpect(status().isOk());
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /cumulative?size=0 — size=0 이면 422 반환")
        void cumulative_sizeZero_returns422() throws Exception {
            mockMvc.perform(get("/api/v1/rankings/cumulative").param("size", "0"))
                    .andExpect(status().isUnprocessableEntity());
        }

        @Test
        @DisplayName("GET /cumulative?size=101 — size=101 이면 422 반환")
        void cumulative_sizeOver100_returns422() throws Exception {
            mockMvc.perform(get("/api/v1/rankings/cumulative").param("size", "101"))
                    .andExpect(status().isUnprocessableEntity());
        }

        @Test
        @DisplayName("GET /cumulative?snapshotDate=invalid — 잘못된 날짜 형식은 400 반환")
        void cumulative_invalidDate_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/rankings/cumulative").param("snapshotDate", "not-a-date"))
                    .andExpect(status().isBadRequest());
        }
    }
}
