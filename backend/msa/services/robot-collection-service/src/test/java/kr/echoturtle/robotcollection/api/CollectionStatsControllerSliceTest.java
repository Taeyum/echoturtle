package kr.echoturtle.robotcollection.api;

import kr.echoturtle.common.web.GlobalExceptionHandler;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.robotcollection.api.dto.TodayStatsResponse;
import kr.echoturtle.robotcollection.api.dto.TodayStatsResponse.TodayStats;
import kr.echoturtle.robotcollection.api.dto.TodayStatsResponse.TrashTypeCount;
import kr.echoturtle.robotcollection.application.CollectionStatsService;
import kr.echoturtle.robotcollection.config.SecurityConfig;
import kr.echoturtle.robotcollection.infrastructure.engagement.RaidActiveCountClient;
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

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * CollectionStatsController 슬라이스 테스트.
 *
 * <p>{@link GlobalExceptionHandler}와 {@link SecurityConfig}를 {@code @Import}하여
 * ProblemDetail 핸들링 및 보안 필터를 활성화한다.
 * {@link CollectionStatsService}는 {@link MockitoBean}으로 대체한다.</p>
 *
 * <p>today-stats 는 {@code permitAll} 로 공개되므로 비인증 요청도 200 을 반환한다.
 * Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.</p>
 *
 * @since 2026-05-16
 */
@WebMvcTest(CollectionStatsController.class)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        CollectionStatsControllerSliceTest.ClockTestConfig.class})
@DisplayName("CollectionStatsController 슬라이스 테스트")
class CollectionStatsControllerSliceTest {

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
    private CollectionStatsService collectionStatsService;

    @MockitoBean
    private RaidActiveCountClient raidActiveCountClient;

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: today-stats 정상 시나리오")
    class TodayStatsHappy {

        @Test
        @DisplayName("GET /today-stats — 정상 응답 시 200 + 6필드 반환 (비인증 허용)")
        void todayStats_정상_6필드_200() throws Exception {
            // given
            final LocalDate today = LocalDate.of(2026, 5, 16);
            final List<TrashTypeCount> byType = List.of(
                    new TrashTypeCount("PLASTIC", 30L, new BigDecimal("60.0")),
                    new TrashTypeCount("METAL", 20L, new BigDecimal("40.0"))
            );
            final TodayStats stats = new TodayStats(50L, 3, 5, "PLASTIC", byType);
            when(collectionStatsService.today()).thenReturn(new TodayStatsResponse(today, stats));

            // when & then — permitAll 이므로 인증 헤더 없이 호출
            mockMvc.perform(get("/api/v1/collections/today-stats"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.date").value("2026-05-16"))
                    .andExpect(jsonPath("$.todayStats.totalCollected").value(50))
                    .andExpect(jsonPath("$.todayStats.activeRobots").value(3))
                    .andExpect(jsonPath("$.todayStats.activeRaids").value(5))
                    .andExpect(jsonPath("$.todayStats.topTrashType").value("PLASTIC"))
                    .andExpect(jsonPath("$.todayStats.collectionByType").isArray())
                    .andExpect(jsonPath("$.todayStats.collectionByType.length()").value(2));
        }

        @Test
        @DisplayName("GET /today-stats — activeRaids 실값 응답 확인")
        void todayStats_activeRaids_실값() throws Exception {
            // given
            final LocalDate today = LocalDate.of(2026, 5, 16);
            final TodayStats stats = new TodayStats(10L, 1, 3, "GLASS",
                    List.of(new TrashTypeCount("GLASS", 10L, new BigDecimal("100.0"))));
            when(collectionStatsService.today()).thenReturn(new TodayStatsResponse(today, stats));

            // when & then
            mockMvc.perform(get("/api/v1/collections/today-stats"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.todayStats.activeRaids").value(3));
        }

        @Test
        @DisplayName("GET /today-stats — collectionByType 의 type/count/percent 필드 정합 확인")
        void todayStats_byType_필드_정합() throws Exception {
            // given
            final LocalDate today = LocalDate.of(2026, 5, 16);
            final List<TrashTypeCount> byType = List.of(
                    new TrashTypeCount("GLASS", 10L, new BigDecimal("100.0"))
            );
            final TodayStats stats = new TodayStats(10L, 1, 0, "GLASS", byType);
            when(collectionStatsService.today()).thenReturn(new TodayStatsResponse(today, stats));

            // when & then
            mockMvc.perform(get("/api/v1/collections/today-stats"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.todayStats.collectionByType[0].type").value("GLASS"))
                    .andExpect(jsonPath("$.todayStats.collectionByType[0].count").value(10))
                    .andExpect(jsonPath("$.todayStats.collectionByType[0].percent").value(100.0));
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /today-stats — totalCollected=0 이면 collectionByType 빈 배열")
        void todayStats_수거없음_빈배열() throws Exception {
            // given
            final LocalDate today = LocalDate.of(2026, 5, 16);
            final TodayStats stats = new TodayStats(0L, 0, 0, null, Collections.emptyList());
            when(collectionStatsService.today()).thenReturn(new TodayStatsResponse(today, stats));

            // when & then
            mockMvc.perform(get("/api/v1/collections/today-stats"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.todayStats.totalCollected").value(0))
                    .andExpect(jsonPath("$.todayStats.activeRobots").value(0))
                    .andExpect(jsonPath("$.todayStats.topTrashType").doesNotExist())
                    .andExpect(jsonPath("$.todayStats.collectionByType").isArray())
                    .andExpect(jsonPath("$.todayStats.collectionByType.length()").value(0));
        }

        @Test
        @DisplayName("GET /today-stats — engagement-service fallback 시 activeRaids=0 응답")
        void todayStats_fallback_activeRaids_0() throws Exception {
            // given — service 단에서 fallback 결과(0)를 반영한 응답 시뮬레이션
            final LocalDate today = LocalDate.of(2026, 5, 16);
            final TodayStats stats = new TodayStats(20L, 2, 0, "PAPER", List.of());
            when(collectionStatsService.today()).thenReturn(new TodayStatsResponse(today, stats));

            // when & then — activeRaids 가 0 이어도 200 정상 응답
            mockMvc.perform(get("/api/v1/collections/today-stats"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.todayStats.activeRaids").value(0));
        }

        @Test
        @DisplayName("GET /today-stats — activeRaids 최대값 허용")
        void todayStats_activeRaids_maxValue() throws Exception {
            // given
            final LocalDate today = LocalDate.of(2026, 5, 16);
            final TodayStats stats = new TodayStats(100L, 5, Integer.MAX_VALUE, "PLASTIC", List.of());
            when(collectionStatsService.today()).thenReturn(new TodayStatsResponse(today, stats));

            // when & then
            mockMvc.perform(get("/api/v1/collections/today-stats"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.todayStats.activeRaids").value(Integer.MAX_VALUE));
        }
    }

    // ─── Negative (30%) ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /today-stats — 비인증 요청도 200 응답 (permitAll)")
        void todayStats_비인증_200() throws Exception {
            // given
            final LocalDate today = LocalDate.of(2026, 5, 16);
            final TodayStats stats = new TodayStats(0L, 0, 0, null, List.of());
            when(collectionStatsService.today()).thenReturn(new TodayStatsResponse(today, stats));

            // when & then — permitAll 이므로 인증 없어도 200
            mockMvc.perform(get("/api/v1/collections/today-stats"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /today-stats — 존재하지 않는 URL 에 4xx 응답")
        void todayStats_없는URL_4xx() throws Exception {
            // 인증이 없으므로 anyRequest().authenticated() 에 걸려 4xx 응답
            mockMvc.perform(get("/api/v1/collections/today-stats/nonexistent"))
                    .andExpect(status().is4xxClientError());
        }

        @Test
        @DisplayName("GET /cumulative/official-count — 제거된 endpoint 는 4xx 응답")
        void cumulativeOfficialCount_제거됨_4xx() throws Exception {
            // endpoint 가 제거되고 인증도 없으므로 anyRequest().authenticated() 에 걸려 4xx 응답
            mockMvc.perform(get("/api/v1/collections/cumulative/official-count"))
                    .andExpect(status().is4xxClientError());
        }
    }
}
