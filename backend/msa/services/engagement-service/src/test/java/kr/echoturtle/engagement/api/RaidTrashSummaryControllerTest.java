package kr.echoturtle.engagement.api;

import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.RaidTrashSummaryQueryService;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.domain.RaidTrashSummary;
import kr.echoturtle.engagement.domain.TrashType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RaidTrashSummaryController 슬라이스 테스트.
 *
 * <p>실제 {@link SecurityConfig} 를 로드하여 공개 GET endpoint 접근과 UUID path binding 계약을 검증한다.</p>
 *
 * @since 2026-05-13
 */
@WebMvcTest(RaidTrashSummaryController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        RaidTrashSummaryControllerTest.ClockConfig.class})
@DisplayName("RaidTrashSummaryController 슬라이스 테스트")
class RaidTrashSummaryControllerTest {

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
    RaidTrashSummaryQueryService raidTrashSummaryQueryService;

    @Test
    @DisplayName("GET /{raidId}/trash-summary — 비인증 요청도 200과 집계 JSON을 반환")
    void getTrashSummary_anonymous_returns200AndBody() throws Exception {
        final UUID raidId = UUID.randomUUID();
        when(this.raidTrashSummaryQueryService.findByRaidId(eq(raidId)))
                .thenReturn(List.of(
                        summary(raidId, TrashType.GLASS, 2),
                        summary(raidId, TrashType.METAL, 1)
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
    @DisplayName("GET /{raidId}/trash-summary — 집계가 없으면 빈 items를 반환")
    void getTrashSummary_noRows_returnsEmptyItems() throws Exception {
        final UUID raidId = UUID.randomUUID();
        when(this.raidTrashSummaryQueryService.findByRaidId(eq(raidId))).thenReturn(List.of());

        this.mockMvc.perform(get("/api/v1/raids/{raidId}/trash-summary", raidId)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    @DisplayName("GET /{raidId}/trash-summary — 잘못된 UUID는 400을 반환")
    void getTrashSummary_invalidUuid_returns400() throws Exception {
        this.mockMvc.perform(get("/api/v1/raids/{raidId}/trash-summary", "not-a-uuid")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(this.raidTrashSummaryQueryService);
    }

    private static RaidTrashSummary summary(final UUID raidId, final TrashType trashType, final int count) {
        return RaidTrashSummary.builder()
                .raidId(raidId)
                .trashType(trashType)
                .count(count)
                .build();
    }
}
