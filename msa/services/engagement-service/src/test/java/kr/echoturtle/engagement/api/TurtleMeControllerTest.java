package kr.echoturtle.engagement.api;

import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.dto.ActivityLogResponse;
import kr.echoturtle.engagement.api.dto.BadgeResponse;
import kr.echoturtle.engagement.api.dto.TurtleStatsResponse;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.ActivityLogQueryService;
import kr.echoturtle.engagement.application.BadgeService;
import kr.echoturtle.engagement.application.TurtleStatsService;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.domain.ActivityLogType;
import kr.echoturtle.engagement.domain.TurtleStats;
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
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TurtleMeController 슬라이스 테스트.
 *
 * <p>Happy 5 / Edge 3 / Negative 5 = 13 케이스 구성.</p>
 *
 * @since 2026-05-17
 */
@WebMvcTest(TurtleMeController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        TurtleMeControllerTest.ClockConfig.class})
@DisplayName("TurtleMeController 슬라이스 테스트")
class TurtleMeControllerTest {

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
    private TurtleStatsService turtleStatsService;

    @MockitoBean
    private ActivityLogQueryService activityLogQueryService;

    @MockitoBean
    private BadgeService badgeService;

    @BeforeEach
    void resetMocks() {
        Mockito.reset(turtleStatsService, activityLogQueryService, badgeService);
    }

    private static UserAuthentication userAuth() {
        return new UserAuthentication(
                new UserPrincipal(UUID.randomUUID(), "USER", "ACTIVE", null));
    }

    private static TurtleStats stubStats(final UUID userId) {
        return TurtleStats.builder().userId(userId).build();
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("GET /turtles/me → 200 + 통계 반환")
        void getMyStats_authenticated_returns200() throws Exception {
            final UserAuthentication auth = userAuth();
            final UUID userId = ((UserPrincipal) auth.getPrincipal()).userId();
            when(turtleStatsService.findByUserId(userId))
                    .thenReturn(stubStats(userId));

            mockMvc.perform(get("/api/v1/turtles/me")
                            .with(authentication(auth)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.level").value(1))
                    .andExpect(jsonPath("$.totalPoints").value(0));
        }

        @Test
        @DisplayName("GET /turtles/me/activities → 200 + cursor pagination 응답")
        void getMyActivities_authenticated_returns200() throws Exception {
            final UserAuthentication auth = userAuth();
            final ActivityLogResponse.Cursor cursor = new ActivityLogResponse.Cursor(
                    List.of(new ActivityLogResponse.Item(
                            UUID.randomUUID(), ActivityLogType.RAID_JOINED,
                            com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode(),
                            Instant.now())),
                    null);
            when(activityLogQueryService.findByUserId(any(), isNull(), any()))
                    .thenReturn(cursor);

            mockMvc.perform(get("/api/v1/turtles/me/activities")
                            .with(authentication(auth)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items").isArray())
                    .andExpect(jsonPath("$.nextCursor").doesNotExist());
        }

        @Test
        @DisplayName("GET /turtles/me/activities?cursor=uuid → cursor 파라미터 전달")
        void getMyActivities_withCursor_returns200() throws Exception {
            final UserAuthentication auth = userAuth();
            final UUID cursorId = UUID.randomUUID();
            when(activityLogQueryService.findByUserId(any(), any(), any()))
                    .thenReturn(new ActivityLogResponse.Cursor(Collections.emptyList(), null));

            mockMvc.perform(get("/api/v1/turtles/me/activities")
                            .param("cursor", cursorId.toString())
                            .with(authentication(auth)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /turtles/me/badges → 200 + 보유 뱃지 목록 반환")
        void getMyBadges_authenticated_returns200() throws Exception {
            final UserAuthentication auth = userAuth();
            when(badgeService.getAllWithOwnership(any()))
                    .thenReturn(Collections.emptyList());

            mockMvc.perform(get("/api/v1/turtles/me/badges")
                            .with(authentication(auth)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isArray());
        }

        @Test
        @DisplayName("GET /turtles/me/activities?size=50 → size 파라미터 적용")
        void getMyActivities_withSize_returns200() throws Exception {
            final UserAuthentication auth = userAuth();
            when(activityLogQueryService.findByUserId(any(), isNull(), any()))
                    .thenReturn(new ActivityLogResponse.Cursor(Collections.emptyList(), null));

            mockMvc.perform(get("/api/v1/turtles/me/activities")
                            .param("size", "50")
                            .with(authentication(auth)))
                    .andExpect(status().isOk());
        }
    }

    // ─── Edge Case ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /turtles/me/activities?size=1 → 최소 size 허용")
        void activitiesSize1_allowed() throws Exception {
            final UserAuthentication auth = userAuth();
            when(activityLogQueryService.findByUserId(any(), any(), any()))
                    .thenReturn(new ActivityLogResponse.Cursor(Collections.emptyList(), null));

            mockMvc.perform(get("/api/v1/turtles/me/activities")
                            .param("size", "1")
                            .with(authentication(auth)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /turtles/me/activities?size=100 → 최대 size 허용")
        void activitiesSize100_allowed() throws Exception {
            final UserAuthentication auth = userAuth();
            when(activityLogQueryService.findByUserId(any(), any(), any()))
                    .thenReturn(new ActivityLogResponse.Cursor(Collections.emptyList(), null));

            mockMvc.perform(get("/api/v1/turtles/me/activities")
                            .param("size", "100")
                            .with(authentication(auth)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /turtles/me/activities?size=101 → 422 INVALID_PARAMETER")
        void activitiesSize101_returns422() throws Exception {
            final UserAuthentication auth = userAuth();

            mockMvc.perform(get("/api/v1/turtles/me/activities")
                            .param("size", "101")
                            .with(authentication(auth)))
                    .andExpect(status().isUnprocessableEntity());
        }
    }

    // ─── Negative Case ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 인증 실패 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /turtles/me 비인증 → 401/403")
        void getMyStats_unauthenticated_returns401Or403() throws Exception {
            mockMvc.perform(get("/api/v1/turtles/me"))
                    .andExpect(result ->
                            org.assertj.core.api.Assertions.assertThat(
                                    result.getResponse().getStatus())
                                    .isIn(401, 403));
        }

        @Test
        @DisplayName("GET /turtles/me/activities 비인증 → 401/403")
        void getMyActivities_unauthenticated_returns401Or403() throws Exception {
            mockMvc.perform(get("/api/v1/turtles/me/activities"))
                    .andExpect(result ->
                            org.assertj.core.api.Assertions.assertThat(
                                    result.getResponse().getStatus())
                                    .isIn(401, 403));
        }

        @Test
        @DisplayName("GET /turtles/me/badges 비인증 → 401/403")
        void getMyBadges_unauthenticated_returns401Or403() throws Exception {
            mockMvc.perform(get("/api/v1/turtles/me/badges"))
                    .andExpect(result ->
                            org.assertj.core.api.Assertions.assertThat(
                                    result.getResponse().getStatus())
                                    .isIn(401, 403));
        }

        @Test
        @DisplayName("GET /turtles/me/activities?size=0 → 422 INVALID_PARAMETER")
        void activitiesSize0_returns422() throws Exception {
            final UserAuthentication auth = userAuth();

            mockMvc.perform(get("/api/v1/turtles/me/activities")
                            .param("size", "0")
                            .with(authentication(auth)))
                    .andExpect(status().isUnprocessableEntity());
        }

        @Test
        @DisplayName("GET /turtles/me/activities?cursor=invalid-uuid → 400")
        void activitiesInvalidCursor_returns400() throws Exception {
            final UserAuthentication auth = userAuth();

            mockMvc.perform(get("/api/v1/turtles/me/activities")
                            .param("cursor", "not-a-uuid")
                            .with(authentication(auth)))
                    .andExpect(status().isBadRequest());
        }
    }
}
