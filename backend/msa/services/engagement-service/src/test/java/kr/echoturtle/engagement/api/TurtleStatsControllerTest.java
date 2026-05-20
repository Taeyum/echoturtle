package kr.echoturtle.engagement.api;

import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.TurtleStatsService;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.domain.TurtleStats;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TurtleStatsController 슬라이스 테스트.
 *
 * <p>{@link EngagementExceptionHandler} 를 @Import 하여 ProblemDetail 핸들링을 활성화한다.
 * {@link UserAuthentication} 을 통해 {@link UserPrincipal} 을 SecurityContext 에 주입한다.</p>
 */
@WebMvcTest(TurtleStatsController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        TurtleStatsControllerTest.ClockConfig.class})
@DisplayName("TurtleStatsController 슬라이스 테스트")
class TurtleStatsControllerTest {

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
    TurtleStatsService turtleStatsService;

    private static UserAuthentication userAuth() {
        return new UserAuthentication(
                new UserPrincipal(UUID.randomUUID(), "USER", "ACTIVE", null));
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("GET /me — 인증 사용자가 본인 통계 조회 시 200 반환")
        void getMyStats_authenticated_returns200() throws Exception {
            final UUID userId = UUID.randomUUID();
            final TurtleStats stats = buildStats(userId);
            when(turtleStatsService.findByUserId(any())).thenReturn(stats);

            mockMvc.perform(get("/api/v1/turtle-stats/me")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.level").isNumber())
                    .andExpect(jsonPath("$.totalPoints").isNumber());
        }

        @Test
        @DisplayName("GET /me — 초기 상태(level=1, exp=0) 응답에 expToNextLevel=100 이 포함된다")
        void getMyStats_initialState_expToNextLevelIs100() throws Exception {
            final UUID userId = UUID.randomUUID();
            final TurtleStats stats = buildStats(userId); // level=1, exp=0
            when(turtleStatsService.findByUserId(any())).thenReturn(stats);

            mockMvc.perform(get("/api/v1/turtle-stats/me")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.expToNextLevel").value(100));
        }

        @Test
        @DisplayName("GET /ranking?limit=5 — 랭킹 조회 시 200 반환")
        void getRanking_withLimit5_returns200() throws Exception {
            final List<TurtleStats> statsList = List.of(
                    buildStats(UUID.randomUUID()),
                    buildStats(UUID.randomUUID())
            );
            when(turtleStatsService.findTopByPoints(5)).thenReturn(statsList);

            mockMvc.perform(get("/api/v1/turtle-stats/ranking").param("limit", "5"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.entries").isArray())
                    .andExpect(jsonPath("$.entries[0].rank").value(1))
                    .andExpect(jsonPath("$.entries[1].rank").value(2));
        }

        @Test
        @DisplayName("GET /ranking — 기본 limit=10 으로 랭킹 조회 시 200 반환")
        void getRanking_defaultLimit_returns200() throws Exception {
            when(turtleStatsService.findTopByPoints(10)).thenReturn(List.of());

            mockMvc.perform(get("/api/v1/turtle-stats/ranking"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.entries").isArray());
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /ranking?limit=1 — 최소 limit 1 로 조회 시 200 반환")
        void getRanking_minLimit_returns200() throws Exception {
            when(turtleStatsService.findTopByPoints(1))
                    .thenReturn(List.of(buildStats(UUID.randomUUID())));

            mockMvc.perform(get("/api/v1/turtle-stats/ranking").param("limit", "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.entries.length()").value(1));
        }

        @Test
        @DisplayName("GET /ranking?limit=100 — 최대 limit 100 으로 조회 시 200 반환")
        void getRanking_maxLimit_returns200() throws Exception {
            when(turtleStatsService.findTopByPoints(100)).thenReturn(List.of());

            mockMvc.perform(get("/api/v1/turtle-stats/ranking").param("limit", "100"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /me — 통계 미존재 사용자도 기본값으로 200 반환")
        void getMyStats_noRecord_returnsDefault() throws Exception {
            final UUID userId = UUID.randomUUID();
            final TurtleStats stats = buildStats(userId);
            when(turtleStatsService.findByUserId(any())).thenReturn(stats);

            mockMvc.perform(get("/api/v1/turtle-stats/me")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.level").value(1));
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /me — 미인증 시 401 반환")
        void getMyStats_unauthenticated_returns401() throws Exception {
            mockMvc.perform(get("/api/v1/turtle-stats/me"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /ranking?limit=0 — limit 0 이면 422 ProblemDetail 반환")
        void getRanking_limitZero_returns422() throws Exception {
            mockMvc.perform(get("/api/v1/turtle-stats/ranking").param("limit", "0"))
                    .andExpect(status().isUnprocessableEntity());
        }

        @Test
        @DisplayName("GET /ranking?limit=101 — limit 초과 시 422 ProblemDetail 반환")
        void getRanking_limitExceeds100_returns422() throws Exception {
            mockMvc.perform(get("/api/v1/turtle-stats/ranking").param("limit", "101"))
                    .andExpect(status().isUnprocessableEntity());
        }
    }

    private static TurtleStats buildStats(final UUID userId) {
        return TurtleStats.builder().userId(userId).build();
    }
}
