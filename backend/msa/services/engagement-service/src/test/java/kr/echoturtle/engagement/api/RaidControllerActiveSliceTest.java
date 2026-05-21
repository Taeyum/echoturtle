package kr.echoturtle.engagement.api;

import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.RaidQueryService;
import kr.echoturtle.engagement.application.RaidService;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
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
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RaidController GET /raids/active 슬라이스 테스트.
 *
 * <p>활성 레이드 단건 조회 endpoint 의 200/204 분기와
 * RaidType 파라미터 처리를 검증한다.</p>
 */
@WebMvcTest(RaidController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        RaidControllerActiveSliceTest.ClockConfig.class})
@DisplayName("RaidController GET /raids/active 슬라이스 테스트")
class RaidControllerActiveSliceTest {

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
        @DisplayName("GET /active?type=OFFICIAL — 활성 OFFICIAL 레이드 존재 시 200 + raidType=OFFICIAL + location.name 반환")
        void getActiveRaid_officialExists_returns200WithBody() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildActiveOfficialRaid(raidId);
            when(raidQueryService.findActiveRaid(eq(RaidType.OFFICIAL)))
                    .thenReturn(Optional.of(raid));

            mockMvc.perform(get("/api/v1/raids/active").param("type", "OFFICIAL"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.raidType").value("OFFICIAL"))
                    .andExpect(jsonPath("$.location.name").value("서울 광화문"))
                    .andExpect(jsonPath("$.capacity").value(50))
                    .andExpect(jsonPath("$.startAt").exists())
                    .andExpect(jsonPath("$.endAt").exists());
        }

        @Test
        @DisplayName("GET /active?type=PRIVATE — PRIVATE 타입도 RaidType.valueOf 로 정상 분기")
        void getActiveRaid_typePrivate_delegatesToQueryService() throws Exception {
            when(raidQueryService.findActiveRaid(eq(RaidType.CITIZEN)))
                    .thenReturn(Optional.empty());

            mockMvc.perform(get("/api/v1/raids/active").param("type", "CITIZEN"))
                    .andExpect(status().isNoContent());
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /active?type=OFFICIAL — 활성 레이드 없음 시 204 No Content 반환")
        void getActiveRaid_noActiveRaid_returns204() throws Exception {
            when(raidQueryService.findActiveRaid(eq(RaidType.OFFICIAL)))
                    .thenReturn(Optional.empty());

            mockMvc.perform(get("/api/v1/raids/active").param("type", "OFFICIAL"))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("GET /active?type=OFFICIAL — 미인증 익명 요청도 200 반환 (permitAll)")
        void getActiveRaid_anonymous_returns200() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildActiveOfficialRaid(raidId);
            when(raidQueryService.findActiveRaid(eq(RaidType.OFFICIAL)))
                    .thenReturn(Optional.of(raid));

            // 인증 헤더 없이 요청
            mockMvc.perform(get("/api/v1/raids/active").param("type", "OFFICIAL"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()));
        }

        @Test
        @DisplayName("GET /active?type=OFFICIAL — endAt > now 인 ACTIVE 레이드가 존재하면 200 반환")
        void getActiveRaid_notExpiredRaid_returns200() throws Exception {
            // endAt > now 인 레이드 — DB 필터 통과하여 서비스가 반환한 결과를 검증
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildActiveOfficialRaid(raidId);
            when(raidQueryService.findActiveRaid(eq(RaidType.OFFICIAL)))
                    .thenReturn(Optional.of(raid));

            mockMvc.perform(get("/api/v1/raids/active").param("type", "OFFICIAL"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.endAt").exists());
        }

        @Test
        @DisplayName("GET /active?type=OFFICIAL — endAt=null 인 ACTIVE 레이드도 정상 반환 (만료 없음)")
        void getActiveRaid_endAtNull_returns200() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raidWithNullEndAt = Raid.builder()
                    .id(raidId)
                    .raidType(RaidType.OFFICIAL)
                    .status(RaidStatus.SCHEDULED)
                    .title("종료일시 없는 레이드")
                    .locationName("서울 시청")
                    .locationLat(37.5666)
                    .locationLng(126.9784)
                    .capacity(100)
                    .scheduledAt(OffsetDateTime.now().minusHours(2))
                    // endAt 미설정 — null 로 빌드됨
                    .build();
            raidWithNullEndAt.activate(OffsetDateTime.now().minusHours(1));
            when(raidQueryService.findActiveRaid(eq(RaidType.OFFICIAL)))
                    .thenReturn(Optional.of(raidWithNullEndAt));

            mockMvc.perform(get("/api/v1/raids/active").param("type", "OFFICIAL"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.endAt").doesNotExist());
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /active — type 파라미터 누락 시 400 반환")
        void getActiveRaid_missingType_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/raids/active"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("GET /active?type=INVALID — 존재하지 않는 RaidType 입력 시 400 + ProblemDetail 반환")
        void getActiveRaid_invalidRaidType_returns400() throws Exception {
            mockMvc.perform(get("/api/v1/raids/active").param("type", "INVALID"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("요청 파라미터 형식이 올바르지 않습니다"));
        }
    }

    private static Raid buildActiveOfficialRaid(final UUID id) {
        final Raid raid = Raid.builder()
                .id(id)
                .raidType(RaidType.OFFICIAL)
                .status(RaidStatus.SCHEDULED)
                .title("공식 레이드 테스트")
                .locationName("서울 광화문")
                .locationLat(37.5759)
                .locationLng(126.9768)
                .capacity(50)
                .scheduledAt(OffsetDateTime.now().minusHours(1))
                .endAt(OffsetDateTime.now().plusHours(2))
                .build();
        raid.activate(OffsetDateTime.now().minusMinutes(30));
        return raid;
    }
}
