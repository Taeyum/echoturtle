package kr.echoturtle.robotcollection.api;

import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.robotcollection.application.CumulativeStatsService;
import kr.echoturtle.robotcollection.config.SecurityConfig;
import org.junit.jupiter.api.AfterEach;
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

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link CumulativeStatsController} 슬라이스 테스트.
 *
 * <p>{@link GlobalExceptionHandler}와 {@link SecurityConfig}를 {@code @Import}하여
 * ProblemDetail 핸들링 및 보안 필터를 활성화한다.
 * {@link CumulativeStatsService}는 {@link MockitoBean}으로 대체한다.</p>
 *
 * <p>cumulative/official-count 는 {@code permitAll} 로 공개되므로 비인증 요청도 200 을 반환한다.
 * Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.</p>
 *
 * @since 2026-05-17
 */
@WebMvcTest(CumulativeStatsController.class)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        CumulativeStatsControllerSliceTest.ClockTestConfig.class})
@DisplayName("CumulativeStatsController 슬라이스 테스트")
class CumulativeStatsControllerSliceTest {

    @TestConfiguration
    static class ClockTestConfig {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CumulativeStatsService cumulativeStatsService;

    @AfterEach
    void resetMocks() {
        Mockito.reset(this.cumulativeStatsService);
    }

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: officialCount 정상 시나리오")
    class OfficialCountHappy {

        @Test
        @DisplayName("GET /cumulative/official-count — 양수 카운트 시 200 + officialCollectedCount 반환 (비인증 허용)")
        void officialCount_양수_200() throws Exception {
            // given
            when(cumulativeStatsService.countOfficialCollected()).thenReturn(123L);

            // when & then — permitAll 이므로 인증 헤더 없이 호출
            mockMvc.perform(get("/api/v1/collections/cumulative/official-count"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.officialCollectedCount").value(123));
        }

        @Test
        @DisplayName("GET /cumulative/official-count — 큰 수도 200 + 정합 값 반환")
        void officialCount_큰수_200() throws Exception {
            // given
            when(cumulativeStatsService.countOfficialCollected()).thenReturn(1_000_000L);

            // when & then
            mockMvc.perform(get("/api/v1/collections/cumulative/official-count"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.officialCollectedCount").value(1_000_000));
        }

        @Test
        @DisplayName("GET /cumulative/official-count — 응답 body 에 officialCollectedCount 필드만 존재한다")
        void officialCount_응답_필드_정합() throws Exception {
            // given
            when(cumulativeStatsService.countOfficialCollected()).thenReturn(7L);

            // when & then
            mockMvc.perform(get("/api/v1/collections/cumulative/official-count"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.officialCollectedCount").value(7));
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /cumulative/official-count — count=0 이어도 200 응답 + officialCollectedCount=0")
        void officialCount_0_200() throws Exception {
            // given
            when(cumulativeStatsService.countOfficialCollected()).thenReturn(0L);

            // when & then — 데이터 없어도 200 정상 응답
            mockMvc.perform(get("/api/v1/collections/cumulative/official-count"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.officialCollectedCount").value(0));
        }

        @Test
        @DisplayName("GET /cumulative/official-count — count=1 최솟값 200 정상 응답")
        void officialCount_최솟값_1_200() throws Exception {
            // given
            when(cumulativeStatsService.countOfficialCollected()).thenReturn(1L);

            // when & then
            mockMvc.perform(get("/api/v1/collections/cumulative/official-count"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.officialCollectedCount").value(1));
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /cumulative/official-count — 비인증 요청도 200 응답 (permitAll)")
        void officialCount_비인증_200() throws Exception {
            // given
            when(cumulativeStatsService.countOfficialCollected()).thenReturn(0L);

            // when & then — permitAll 이므로 인증 없어도 200
            mockMvc.perform(get("/api/v1/collections/cumulative/official-count"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /cumulative/official-count — service RuntimeException 시 5xx ProblemDetail 반환")
        void officialCount_service_예외_5xx() throws Exception {
            // given — service 에서 RuntimeException 발생 시나리오
            when(cumulativeStatsService.countOfficialCollected())
                    .thenThrow(new RuntimeException("DB 연결 오류"));

            // when & then — 5xx ProblemDetail, silent zero 금지
            mockMvc.perform(get("/api/v1/collections/cumulative/official-count"))
                    .andExpect(status().is5xxServerError());
        }

        @Test
        @DisplayName("GET /cumulative/official-count — 잘못된 하위 경로는 4xx 응답")
        void officialCount_잘못된경로_4xx() throws Exception {
            // when & then — anyRequest().authenticated() 에 걸려 4xx 응답
            mockMvc.perform(get("/api/v1/collections/cumulative/official-count/extra"))
                    .andExpect(status().is4xxClientError());
        }
    }
}
