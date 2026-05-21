package kr.echoturtle.engagement.api;

import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.RaidQueryService;
import kr.echoturtle.engagement.application.RaidService;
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
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RaidController GET /raids/{raidId}/participants-count 슬라이스 테스트.
 *
 * <p>참여자 수 조회 endpoint 의 count 반환, 레이드 미존재 시 0 반환,
 * 잘못된 UUID 형식에 대한 400 처리를 검증한다.</p>
 */
@WebMvcTest(RaidController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        RaidControllerParticipantsCountSliceTest.ClockConfig.class})
@DisplayName("RaidController GET /raids/{raidId}/participants-count 슬라이스 테스트")
class RaidControllerParticipantsCountSliceTest {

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
    RaidService raidService;

    @MockitoBean
    RaidQueryService raidQueryService;

    @MockitoBean
    kr.echoturtle.engagement.application.HomeRaidQueryService homeRaidQueryService;

    @MockitoBean
    RaidResponseFactory raidResponseFactory;

    @MockitoBean
    RaidActorResolver raidActorResolver;

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("GET /{raidId}/participants-count — 참여자 5명 시 200 + count=5 반환")
        void getParticipantsCount_fiveParticipants_returns200WithCount() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(raidQueryService.countParticipants(eq(raidId))).thenReturn(5L);

            mockMvc.perform(get("/api/v1/raids/{raidId}/participants-count", raidId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.count").value(5));
        }

        @Test
        @DisplayName("GET /{raidId}/participants-count — 미인증 익명 요청도 200 반환 (permitAll)")
        void getParticipantsCount_anonymous_returns200() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(raidQueryService.countParticipants(eq(raidId))).thenReturn(3L);

            mockMvc.perform(get("/api/v1/raids/{raidId}/participants-count", raidId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.count").value(3));
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /{raidId}/participants-count — 레이드 미존재 시 200 + count=0 반환 (404 미사용)")
        void getParticipantsCount_raidNotExists_returns200WithZero() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(raidQueryService.countParticipants(eq(raidId))).thenReturn(0L);

            mockMvc.perform(get("/api/v1/raids/{raidId}/participants-count", raidId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.count").value(0));
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /not-a-uuid/participants-count — 잘못된 UUID 형식 시 400 반환")
        void getParticipantsCount_invalidUuidFormat_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/raids/{raidId}/participants-count", "not-a-uuid"))
                    .andExpect(status().isBadRequest());
        }
    }
}
