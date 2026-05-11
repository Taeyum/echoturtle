package kr.echoturtle.engagement.api;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.RaidRecordQueryService;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.error.EngagementErrorCode;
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
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RaidRecordController 슬라이스 테스트.
 *
 * <p>{@link EngagementExceptionHandler} 를 @Import 하여 ProblemDetail 핸들링을 활성화한다.
 * photo-service 미연동으로 photos 는 항상 빈 배열이며, 가시성 필터링은 Phase B 에서 활성화된다.</p>
 */
@WebMvcTest(RaidRecordController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        RaidRecordControllerTest.ClockConfig.class})
@DisplayName("RaidRecordController 슬라이스 테스트")
class RaidRecordControllerTest {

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
    RaidRecordQueryService raidRecordQueryService;

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("GET /official/{raidId} — 비인증 요청으로 공식 레이드 기록 200 반환")
        void getOfficialRecord_unauthenticated_returns200() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildCompletedRaid(raidId, RaidType.OFFICIAL);
            when(raidRecordQueryService.findOfficialCompleted(raidId)).thenReturn(raid);

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.raidType").value("OFFICIAL"))
                    .andExpect(jsonPath("$.status").value("COMPLETED"));
        }

        @Test
        @DisplayName("GET /citizen/{raidId} — 비인증 요청으로 시민 레이드 기록 200 반환")
        void getCitizenRecord_unauthenticated_returns200() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildCompletedRaid(raidId, RaidType.CITIZEN);
            when(raidRecordQueryService.findCitizenCompleted(raidId)).thenReturn(raid);

            mockMvc.perform(get("/api/v1/raid-records/citizen/{raidId}", raidId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidType").value("CITIZEN"));
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /official/{raidId} — photos 필드는 항상 빈 배열 반환 (photo-service 연동 전)")
        void getOfficialRecord_photosAlwaysEmpty() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildCompletedRaid(raidId, RaidType.OFFICIAL);
            when(raidRecordQueryService.findOfficialCompleted(raidId)).thenReturn(raid);

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos.length()").value(0));
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /official/{raidId} — 레이드 없으면 404 ProblemDetail 반환")
        void getOfficialRecord_notFound_returns404() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(raidRecordQueryService.findOfficialCompleted(raidId))
                    .thenThrow(new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ENG_001"));
        }

        @Test
        @DisplayName("GET /citizen/{raidId} — 시민 레이드 없으면 404 ProblemDetail 반환")
        void getCitizenRecord_notFound_returns404() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(raidRecordQueryService.findCitizenCompleted(raidId))
                    .thenThrow(new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

            mockMvc.perform(get("/api/v1/raid-records/citizen/{raidId}", raidId))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ENG_001"));
        }

        @Test
        @DisplayName("GET /official/{잘못된UUID} — UUID 형식 오류 시 400 반환")
        void getOfficialRecord_invalidUuid_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/raid-records/official/not-a-uuid"))
                    .andExpect(status().isBadRequest());
        }
    }

    private static Raid buildCompletedRaid(final UUID id, final RaidType type) {
        final Raid raid = Raid.builder()
                .id(id)
                .raidType(type)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.SCHEDULED)
                .title("완료된 레이드")
                .description("설명")
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().minusDays(1))
                .endAt(OffsetDateTime.now().minusHours(1))
                .build();
        raid.activate(OffsetDateTime.now().minusDays(1).plusMinutes(30));
        raid.complete(OffsetDateTime.now().minusHours(1));
        return raid;
    }
}
