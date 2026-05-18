package kr.echoturtle.engagement.api;

import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.dto.RaidLiveTrashPhotosResponse;
import kr.echoturtle.engagement.api.dto.RaidLiveTrashPhotosResponse.DetectionPhotoItem;
import kr.echoturtle.engagement.api.dto.RaidLiveTrashStatsResponse;
import kr.echoturtle.engagement.api.dto.RaidLiveTrashStatsResponse.TrashTypeCount;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.LiveTrashStatsQueryService;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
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
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RaidLiveTrashController 슬라이스 테스트.
 *
 * <p>실제 {@link SecurityConfig} 를 로드하여 공개 GET endpoint 의 비인증 접근 허용과
 * 파라미터 바인딩 계약을 검증한다.</p>
 *
 * @since 2026-05-18
 */
@WebMvcTest(RaidLiveTrashController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        RaidLiveTrashControllerTest.ClockConfig.class})
@DisplayName("RaidLiveTrashController 슬라이스 테스트")
class RaidLiveTrashControllerTest {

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
    LiveTrashStatsQueryService liveTrashStatsQueryService;

    private static final UUID RAID_ID = UUID.fromString("a1b2c3d4-e5f6-7890-abcd-ef1234567890");
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-05-18T10:00:00+09:00");

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 조회")
    class HappyPath {

        @Test
        @DisplayName("GET /{raidId}/trash-stats/live — 비인증 요청도 200과 통계 JSON을 반환한다")
        void getLiveTrashStats_anonymous_returns200() throws Exception {
            // given
            final RaidLiveTrashStatsResponse response = new RaidLiveTrashStatsResponse(
                    RAID_ID, 13L,
                    List.of(
                            new TrashTypeCount(1, "plastic", 10L),
                            new TrashTypeCount(2, "glass", 3L)
                    ),
                    NOW
            );
            when(liveTrashStatsQueryService.findLiveStats(eq(RAID_ID))).thenReturn(response);

            // when / then
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stats/live", RAID_ID)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(RAID_ID.toString()))
                    .andExpect(jsonPath("$.totalCount").value(13))
                    .andExpect(jsonPath("$.collectionByType.length()").value(2))
                    .andExpect(jsonPath("$.collectionByType[0].classId").value(1))
                    .andExpect(jsonPath("$.collectionByType[0].className").value("plastic"))
                    .andExpect(jsonPath("$.collectionByType[0].count").value(10));
        }

        @Test
        @DisplayName("GET /{raidId}/trash-photos/live — 비인증 요청도 200과 사진 목록 JSON을 반환한다")
        void getLiveTrashPhotos_anonymous_returns200() throws Exception {
            // given
            final UUID detectionId = UUID.randomUUID();
            final RaidLiveTrashPhotosResponse response = new RaidLiveTrashPhotosResponse(
                    RAID_ID, 1,
                    List.of(new DetectionPhotoItem(detectionId, 1, "plastic", "https://example.com/img.jpg", NOW))
            );
            when(liveTrashStatsQueryService.findLiveTrashPhotos(eq(RAID_ID), eq(1), eq(20)))
                    .thenReturn(response);

            // when / then
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-photos/live", RAID_ID)
                            .param("classId", "1")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(RAID_ID.toString()))
                    .andExpect(jsonPath("$.classId").value(1))
                    .andExpect(jsonPath("$.photos.length()").value(1))
                    .andExpect(jsonPath("$.photos[0].className").value("plastic"))
                    .andExpect(jsonPath("$.photos[0].imageUrl").value("https://example.com/img.jpg"));
        }

        @Test
        @DisplayName("GET /{raidId}/trash-stats/live — collectionByType 가 비어도 200과 빈 배열을 반환한다")
        void getLiveTrashStats_emptyItems_returns200WithEmptyArray() throws Exception {
            // given
            final RaidLiveTrashStatsResponse response = new RaidLiveTrashStatsResponse(
                    RAID_ID, 0L, List.of(), NOW
            );
            when(liveTrashStatsQueryService.findLiveStats(eq(RAID_ID))).thenReturn(response);

            // when / then
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stats/live", RAID_ID)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalCount").value(0))
                    .andExpect(jsonPath("$.collectionByType").isArray())
                    .andExpect(jsonPath("$.collectionByType.length()").value(0));
        }

        @Test
        @DisplayName("GET /{raidId}/trash-photos/live — size 파라미터 지정 시 해당 값으로 서비스를 호출한다")
        void getLiveTrashPhotos_customSize_callsServiceWithGivenSize() throws Exception {
            // given
            final RaidLiveTrashPhotosResponse response = new RaidLiveTrashPhotosResponse(
                    RAID_ID, 2, List.of()
            );
            when(liveTrashStatsQueryService.findLiveTrashPhotos(eq(RAID_ID), eq(2), eq(5)))
                    .thenReturn(response);

            // when / then
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-photos/live", RAID_ID)
                            .param("classId", "2")
                            .param("size", "5")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.classId").value(2))
                    .andExpect(jsonPath("$.photos").isArray());
        }
    }

    // ─── Edge Case ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계값 파라미터")
    class EdgeCase {

        @Test
        @DisplayName("GET /{raidId}/trash-photos/live — size=1 최솟값은 정상 처리한다")
        void getLiveTrashPhotos_sizeMin_returns200() throws Exception {
            // given
            when(liveTrashStatsQueryService.findLiveTrashPhotos(eq(RAID_ID), eq(1), eq(1)))
                    .thenReturn(new RaidLiveTrashPhotosResponse(RAID_ID, 1, List.of()));

            // when / then
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-photos/live", RAID_ID)
                            .param("classId", "1")
                            .param("size", "1")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /{raidId}/trash-photos/live — size=50 최댓값은 정상 처리한다")
        void getLiveTrashPhotos_sizeMax_returns200() throws Exception {
            // given
            when(liveTrashStatsQueryService.findLiveTrashPhotos(eq(RAID_ID), eq(1), eq(50)))
                    .thenReturn(new RaidLiveTrashPhotosResponse(RAID_ID, 1, List.of()));

            // when / then
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-photos/live", RAID_ID)
                            .param("classId", "1")
                            .param("size", "50")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk());
        }
    }

    // ─── Negative ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 실패 경로")
    class NegativeCase {

        @Test
        @DisplayName("GET /{raidId}/trash-stats/live — 서비스가 ENG_001 던지면 404로 응답한다")
        void getLiveTrashStats_raidNotFound_returns404() throws Exception {
            // given
            when(liveTrashStatsQueryService.findLiveStats(eq(RAID_ID)))
                    .thenThrow(new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

            // when / then
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-stats/live", RAID_ID)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("GET /{raidId}/trash-photos/live — 서비스가 ENG_001 던지면 404로 응답한다")
        void getLiveTrashPhotos_raidNotFound_returns404() throws Exception {
            // given
            when(liveTrashStatsQueryService.findLiveTrashPhotos(eq(RAID_ID), eq(1), eq(20)))
                    .thenThrow(new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

            // when / then
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-photos/live", RAID_ID)
                            .param("classId", "1")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("GET /{raidId}/trash-photos/live — classId 파라미터 누락 시 400을 반환한다")
        void getLiveTrashPhotos_missingClassId_returns400() throws Exception {
            // when / then
            // classId 가 없으면 MissingServletRequestParameterException → 400 Bad Request
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-photos/live", RAID_ID)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("GET /{raidId}/trash-photos/live — size=0 최솟값 위반 시 422를 반환한다")
        void getLiveTrashPhotos_sizeZero_returns422() throws Exception {
            // when / then
            // @Min(1) 위반은 ConstraintViolationException → ENG_004 INVALID_PARAMETER (422 UNPROCESSABLE_ENTITY)
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-photos/live", RAID_ID)
                            .param("classId", "1")
                            .param("size", "0")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isUnprocessableEntity());
        }

        @Test
        @DisplayName("GET /{raidId}/trash-photos/live — size=51 최댓값 초과 시 422를 반환한다")
        void getLiveTrashPhotos_sizeOverMax_returns422() throws Exception {
            // when / then
            // @Max(50) 위반은 ConstraintViolationException → ENG_004 INVALID_PARAMETER (422 UNPROCESSABLE_ENTITY)
            mockMvc.perform(get("/api/v1/raids/{raidId}/trash-photos/live", RAID_ID)
                            .param("classId", "1")
                            .param("size", "51")
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isUnprocessableEntity());
        }
    }
}
