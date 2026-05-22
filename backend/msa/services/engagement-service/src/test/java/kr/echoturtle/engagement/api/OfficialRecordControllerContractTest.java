package kr.echoturtle.engagement.api;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse.Heatmap;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse.Location;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse.Summary;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse.UncollectedMetric;
import kr.echoturtle.engagement.application.dto.OfficialRecordDetailResponse.UncollectedStatus;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.OfficialRecordQueryService;
import kr.echoturtle.engagement.application.RaidQueryService;
import kr.echoturtle.engagement.application.RaidRecordQueryService;
import kr.echoturtle.engagement.application.port.UserLookupPort;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.infrastructure.persistence.EngagementParticipationRepository;
import kr.echoturtle.engagement.record.application.TrashPhotoQueryService;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.error.EngagementErrorCode;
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
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RaidRecordController — officialRecordDetail 엔드포인트 슬라이스 테스트.
 *
 * <p>비인증 요청(permitAll) 기준으로 응답 계약을 검증한다.</p>
 */
@WebMvcTest(RaidRecordController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        OfficialRecordControllerContractTest.ClockConfig.class})
@DisplayName("OfficialRecordDetail 엔드포인트 계약 테스트")
class OfficialRecordControllerContractTest {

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
    OfficialRecordQueryService officialRecordQueryService;

    @MockitoBean
    RaidRecordQueryService raidRecordQueryService;

    @MockitoBean
    TrashPhotoQueryService trashPhotoQueryService;

    @MockitoBean
    RaidResponseFactory raidResponseFactory;

    @MockitoBean
    RaidQueryService raidQueryService;

    @MockitoBean
    EngagementParticipationRepository engagementParticipationRepository;

    @MockitoBean
    UserLookupPort userLookupPort;

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("비인증 요청으로 공식 레이드 상세 200 반환 + 모든 핵심 필드 검증")
        void getOfficialDetail_unauthenticated_returns200WithAllFields() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(officialRecordQueryService.findOfficialDetail(raidId))
                    .thenReturn(buildDetailResponse(raidId, true));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.type").value("OFFICIAL"))
                    .andExpect(jsonPath("$.status").value("COMPLETED"))
                    .andExpect(jsonPath("$.title").value("공식 레이드"))
                    .andExpect(jsonPath("$.description").value("설명"))
                    .andExpect(jsonPath("$.location.name").value("한강공원"))
                    .andExpect(jsonPath("$.location.lat").value(37.5))
                    .andExpect(jsonPath("$.location.lng").value(126.9))
                    .andExpect(jsonPath("$.summary.participantCount").value(10))
                    .andExpect(jsonPath("$.summary.collectedCount").value(0))
                    .andExpect(jsonPath("$.summary.uncollected.status").value("NOT_AVAILABLE"))
                    .andExpect(jsonPath("$.summary.uncollected.count").doesNotExist())
                    .andExpect(jsonPath("$.heatmap.tiles").isArray())
                    .andExpect(jsonPath("$.heatmap.tiles.length()").value(0))
                    .andExpect(jsonPath("$.collectionByType").isArray())
                    .andExpect(jsonPath("$.collectionByType.length()").value(0));
        }

        @Test
        @DisplayName("location 이 null 인 경우 200 응답 + location 필드 null")
        void getOfficialDetail_locationNull_returns200WithNullLocation() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(officialRecordQueryService.findOfficialDetail(raidId))
                    .thenReturn(buildDetailResponse(raidId, false));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.location").doesNotExist());
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("collectionByType 빈 배열 + heatmap tiles 빈 배열 — Phase 1 기본값")
        void getOfficialDetail_phase1_collectionAndHeatmapEmpty() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(officialRecordQueryService.findOfficialDetail(raidId))
                    .thenReturn(buildDetailResponse(raidId, true));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.collectionByType").isArray())
                    .andExpect(jsonPath("$.heatmap.tiles").isArray());
        }

        @Test
        @DisplayName("startAt·endAt 이 null 인 경우 필드 누락 허용")
        void getOfficialDetail_nullStartEndAt_returns200() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(officialRecordQueryService.findOfficialDetail(raidId))
                    .thenReturn(buildDetailResponseNullStartEnd(raidId));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.scheduledAt").exists());
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("레이드 미존재 시 404 ProblemDetail + code=ENG_001")
        void getOfficialDetail_notFound_returns404() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(officialRecordQueryService.findOfficialDetail(raidId))
                    .thenThrow(new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ENG_001"));
        }

        @Test
        @DisplayName("UUID 형식 오류 시 400 반환")
        void getOfficialDetail_invalidUuid_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/raid-records/official/not-a-uuid"))
                    .andExpect(status().isBadRequest());
        }
    }

    // ─── Test Fixtures ─────────────────────────────────────────────────────────

    private static OfficialRecordDetailResponse buildDetailResponse(
            final UUID raidId, final boolean withLocation) {
        final Location location = withLocation
                ? new Location("한강공원", 37.5, 126.9)
                : null;
        return new OfficialRecordDetailResponse(
                raidId,
                RaidType.OFFICIAL,
                RaidStatus.COMPLETED,
                "공식 레이드",
                "설명",
                location,
                Instant.parse("2026-05-10T10:00:00Z"),
                Instant.parse("2026-05-10T10:30:00Z"),
                Instant.parse("2026-05-10T12:00:00Z"),
                new Summary(10L, 0L,
                        new UncollectedMetric(UncollectedStatus.NOT_AVAILABLE, null)),
                new Heatmap(List.of()),
                List.of()
        );
    }

    private static OfficialRecordDetailResponse buildDetailResponseNullStartEnd(final UUID raidId) {
        return new OfficialRecordDetailResponse(
                raidId,
                RaidType.OFFICIAL,
                RaidStatus.COMPLETED,
                "공식 레이드",
                null,
                null,
                Instant.parse("2026-05-10T10:00:00Z"),
                null,
                null,
                new Summary(0L, 0L,
                        new UncollectedMetric(UncollectedStatus.NOT_AVAILABLE, null)),
                new Heatmap(List.of()),
                List.of()
        );
    }
}
