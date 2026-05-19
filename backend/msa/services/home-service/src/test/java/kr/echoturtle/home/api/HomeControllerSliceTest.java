package kr.echoturtle.home.api;

import kr.echoturtle.home.application.HomeActiveService;
import kr.echoturtle.home.config.SecurityConfig;
import kr.echoturtle.home.dto.HomeActiveResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link HomeController} WebMvcTest 슬라이스 테스트.
 *
 * <p>monolithic-app parity 로 {@code /api/v1/home/active} 는 permitAll 이다.
 * 인증 헤더 유무와 무관하게 200 응답을 보장하며, composite 응답 직렬화를 검증한다.</p>
 *
 * @since 2026-05-18
 */
@WebMvcTest(HomeController.class)
@Import(SecurityConfig.class)
@DisplayName("HomeController 슬라이스 테스트")
class HomeControllerSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HomeActiveService homeActiveService;

    // ─── Happy Path (40%) ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 인증된 요청")
    class HappyCase {

        @Test
        @DisplayName("X-User-Id 헤더 있음 — 200 OK + hasActiveRaid 필드 포함")
        void getHomeActive_인증_200() throws Exception {
            // given
            final HomeActiveResponse response = buildResponse(true);
            when(homeActiveService.getActiveComposite()).thenReturn(response);

            // when/then
            mockMvc.perform(get("/api/v1/home/active")
                            .header("X-User-Id", UUID.randomUUID().toString())
                            .header("X-User-Role", "USER"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hasActiveRaid").value(true))
                    .andExpect(jsonPath("$.todayStats.totalCollected").value(42))
                    .andExpect(jsonPath("$.cumulativeStats.officialCollectedCount").value(100));
        }

        @Test
        @DisplayName("hasActiveRaid=false 응답 — activeRaid 필드가 null 로 직렬화")
        void getHomeActive_레이드없음_activeRaid_null() throws Exception {
            // given
            final HomeActiveResponse response = buildResponse(false);
            when(homeActiveService.getActiveComposite()).thenReturn(response);

            // when/then
            mockMvc.perform(get("/api/v1/home/active")
                            .header("X-User-Id", UUID.randomUUID().toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hasActiveRaid").value(false))
                    .andExpect(jsonPath("$.activeRaid").doesNotExist());
        }
    }

    // ─── Edge Case (30%) ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("robots 빈 목록 — robots 필드가 빈 배열로 직렬화")
        void getHomeActive_robots_empty() throws Exception {
            // given
            final HomeActiveResponse response = new HomeActiveResponse(
                    false,
                    new HomeActiveResponse.TodayStats(0L, 0L),
                    new HomeActiveResponse.CumulativeStats(0L, 0L),
                    null,
                    List.of(),
                    ""
            );
            when(homeActiveService.getActiveComposite()).thenReturn(response);

            // when/then
            mockMvc.perform(get("/api/v1/home/active")
                            .header("X-User-Id", UUID.randomUUID().toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.robots").isArray())
                    .andExpect(jsonPath("$.robots").isEmpty());
        }
    }

    // ─── Anonymous (permitAll) Case ───────────────────────────────────────────

    @Nested
    @DisplayName("Anonymous: 비로그인 호출 (monolithic parity, permitAll)")
    class AnonymousCase {

        @Test
        @DisplayName("X-User-Id 헤더 없음 — 비로그인도 200 OK")
        void getHomeActive_미인증_200() throws Exception {
            // given
            final HomeActiveResponse response = buildResponse(false);
            when(homeActiveService.getActiveComposite()).thenReturn(response);

            // when/then
            mockMvc.perform(get("/api/v1/home/active"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.hasActiveRaid").value(false));
        }

        @Test
        @DisplayName("X-User-Id 가 빈 문자열 — 200 OK (헤더 무시, anonymous)")
        void getHomeActive_빈userId_200() throws Exception {
            // given
            final HomeActiveResponse response = buildResponse(false);
            when(homeActiveService.getActiveComposite()).thenReturn(response);

            // when/then
            mockMvc.perform(get("/api/v1/home/active")
                            .header("X-User-Id", ""))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("X-User-Id 가 잘못된 UUID 형식 — 200 OK (TrustedHeaderAuthFilter 무시, anonymous)")
        void getHomeActive_잘못된UUID_200() throws Exception {
            // given
            final HomeActiveResponse response = buildResponse(false);
            when(homeActiveService.getActiveComposite()).thenReturn(response);

            // when/then
            mockMvc.perform(get("/api/v1/home/active")
                            .header("X-User-Id", "not-a-uuid"))
                    .andExpect(status().isOk());
        }
    }

    private static HomeActiveResponse buildResponse(final boolean hasActiveRaid) {
        final HomeActiveResponse.ActiveRaidSummary raidSummary = hasActiveRaid
                ? new HomeActiveResponse.ActiveRaidSummary(
                        UUID.randomUUID(), "OFFICIAL", "테스트 레이드",
                        new HomeActiveResponse.Location("공원", 37.5, 127.0),
                        20, 5L, null, null)
                : null;

        return new HomeActiveResponse(
                hasActiveRaid,
                new HomeActiveResponse.TodayStats(42L, hasActiveRaid ? 5L : 0L),
                new HomeActiveResponse.CumulativeStats(100L, 80L),
                raidSummary,
                List.of(),
                ""
        );
    }
}
