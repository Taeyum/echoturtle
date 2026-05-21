package kr.echoturtle.engagement.api;

import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.RaidQueryService;
import kr.echoturtle.engagement.application.RaidService;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.domain.RaidType;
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

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RaidController GET /raids/active-count 슬라이스 테스트.
 *
 * <p>유형별 활성 레이드 수 조회 endpoint 의 count 반환,
 * 만료 레이드 제외, 잘못된 type 입력에 대한 400 처리를 검증한다.</p>
 */
@WebMvcTest(RaidController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        RaidControllerActiveCountSliceTest.ClockConfig.class})
@DisplayName("RaidController GET /raids/active-count 슬라이스 테스트")
class RaidControllerActiveCountSliceTest {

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
        @DisplayName("GET /active-count?type=OFFICIAL — 활성 OFFICIAL 레이드 3건 시 200 + count=3 반환")
        void getActiveCount_officialThreeActive_returns200WithCount3() throws Exception {
            when(raidQueryService.countActive(eq(RaidType.OFFICIAL))).thenReturn(3);

            mockMvc.perform(get("/api/v1/raids/active-count").param("type", "OFFICIAL"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidType").value("OFFICIAL"))
                    .andExpect(jsonPath("$.count").value(3));
        }

        @Test
        @DisplayName("GET /active-count?type=CITIZEN — 활성 CITIZEN 레이드 없음 시 200 + count=0 반환")
        void getActiveCount_citizenZeroActive_returns200WithCount0() throws Exception {
            when(raidQueryService.countActive(eq(RaidType.CITIZEN))).thenReturn(0);

            mockMvc.perform(get("/api/v1/raids/active-count").param("type", "CITIZEN"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidType").value("CITIZEN"))
                    .andExpect(jsonPath("$.count").value(0));
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /active-count?type=OFFICIAL — 미인증 익명 요청도 200 반환 (permitAll)")
        void getActiveCount_anonymous_returns200() throws Exception {
            // endAt 필터로 만료 레이드가 제외된 count 를 서비스가 반환하는 것을 검증
            // (DB 레벨 필터는 RaidRepository 단위 테스트에서 검증 — 슬라이스는 API 계약만 확인)
            when(raidQueryService.countActive(eq(RaidType.OFFICIAL))).thenReturn(1);

            // 인증 헤더 없이 요청
            mockMvc.perform(get("/api/v1/raids/active-count").param("type", "OFFICIAL"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.count").value(1));
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /active-count?type=INVALID — 존재하지 않는 RaidType 입력 시 400 + ProblemDetail 반환")
        void getActiveCount_invalidType_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/raids/active-count").param("type", "INVALID"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("요청 파라미터 형식이 올바르지 않습니다"));
        }
    }
}
