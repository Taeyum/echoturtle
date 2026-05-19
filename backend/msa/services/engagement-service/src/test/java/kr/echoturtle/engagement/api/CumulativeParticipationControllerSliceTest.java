package kr.echoturtle.engagement.api;

import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.CumulativeOfficialParticipantsCountService;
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

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link CumulativeParticipationController} 슬라이스 테스트.
 *
 * <p>공식 레이드 누적 참여자 수 endpoint 의 정상 응답, 0 경계값,
 * anonymous 접근 허용(permitAll)을 검증한다.
 * Happy : Edge : Negative = 40 : 30 : 30.</p>
 *
 * @since 2026-05-19
 */
@WebMvcTest(CumulativeParticipationController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        CumulativeParticipationControllerSliceTest.ClockConfig.class})
@DisplayName("CumulativeParticipationController 슬라이스 테스트")
class CumulativeParticipationControllerSliceTest {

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
    CumulativeOfficialParticipantsCountService cumulativeOfficialParticipantsCountService;

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyCase {

        @Test
        @DisplayName("GET /cumulative/official-count — 참여자 500명 시 200 + officialParticipantCount=500")
        void getCumulativeOfficialCount_정상값_200반환() throws Exception {
            // given
            when(cumulativeOfficialParticipantsCountService.countOfficialParticipants())
                    .thenReturn(500L);

            // when / then
            mockMvc.perform(get("/api/v1/participations/cumulative/official-count"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.officialParticipantCount").value(500));
        }

        @Test
        @DisplayName("GET /cumulative/official-count — 미인증 anonymous 요청도 200 반환 (permitAll)")
        void getCumulativeOfficialCount_anonymous_200반환() throws Exception {
            // given
            when(cumulativeOfficialParticipantsCountService.countOfficialParticipants())
                    .thenReturn(123L);

            // when / then — 인증 헤더 없는 anonymous 요청
            mockMvc.perform(get("/api/v1/participations/cumulative/official-count"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.officialParticipantCount").value(123));
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /cumulative/official-count — count=0 경계값 이어도 200 + 0 반환")
        void getCumulativeOfficialCount_count_zero_200반환() throws Exception {
            // given — 참여 데이터 없는 초기 상태
            when(cumulativeOfficialParticipantsCountService.countOfficialParticipants())
                    .thenReturn(0L);

            // when / then
            mockMvc.perform(get("/api/v1/participations/cumulative/official-count"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.officialParticipantCount").value(0));
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /cumulative/official-count — service fallback 0 반환 시 200 + 0 필드 확인")
        void getCumulativeOfficialCount_fallback0_200반환() throws Exception {
            // given — engagement-service 장애 시 client fallback 이 0 을 반환하고,
            //         service 도 0 을 그대로 반환하는 시나리오 검증
            when(cumulativeOfficialParticipantsCountService.countOfficialParticipants())
                    .thenReturn(0L);

            // when / then — fallback 0 도 200 으로 반환 (home-service 는 0 을 정상값으로 사용)
            mockMvc.perform(get("/api/v1/participations/cumulative/official-count"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.officialParticipantCount").value(0));
        }
    }
}
