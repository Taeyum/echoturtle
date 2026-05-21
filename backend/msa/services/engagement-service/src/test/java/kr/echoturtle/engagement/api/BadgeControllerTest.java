package kr.echoturtle.engagement.api;

import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.BadgeService;
import kr.echoturtle.engagement.application.BadgeService.BadgeWithOwnership;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.domain.Badge;
import kr.echoturtle.engagement.domain.UserBadge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * BadgeController 슬라이스 테스트.
 *
 * <p>{@link EngagementExceptionHandler} 를 @Import 하여 ProblemDetail 핸들링을 활성화한다.
 * {@link UserAuthentication} 을 통해 {@link UserPrincipal} 을 SecurityContext 에 주입한다.</p>
 */
@WebMvcTest(BadgeController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        BadgeControllerTest.ClockConfig.class})
@DisplayName("BadgeController 슬라이스 테스트")
class BadgeControllerTest {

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
    BadgeService badgeService;

    @BeforeEach
    void resetMocks() {
        Mockito.reset(badgeService);
    }

    private static UserAuthentication userAuth() {
        return new UserAuthentication(
                new UserPrincipal(UUID.randomUUID(), "USER", "ACTIVE", null));
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("GET / — 비인증 요청 시 owned=null 인 뱃지 목록 200 반환")
        void getAllBadges_unauthenticated_returnsOwnedNull() throws Exception {
            final Badge badge = buildBadge(UUID.randomUUID(), "BADGE_001", "첫 수거");
            when(badgeService.getAllWithOwnership(isNull()))
                    .thenReturn(List.of(new BadgeWithOwnership(badge, null)));

            mockMvc.perform(get("/api/v1/badges"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].title").value("첫 수거"))
                    .andExpect(jsonPath("$[0].owned").doesNotExist());
        }

        @Test
        @DisplayName("GET / — 인증 사용자 요청 시 owned 필드가 채워진 뱃지 목록 200 반환")
        void getAllBadges_authenticated_returnsWithOwned() throws Exception {
            final UUID badgeId = UUID.randomUUID();
            final Badge badge = buildBadge(badgeId, "BADGE_001", "첫 수거");
            final UserBadge userBadge = buildUserBadge(UUID.randomUUID(), badgeId);
            when(badgeService.getAllWithOwnership(any()))
                    .thenReturn(List.of(new BadgeWithOwnership(badge, userBadge)));

            mockMvc.perform(get("/api/v1/badges")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].owned").value(true));
        }

        @Test
        @DisplayName("GET /me — 인증 사용자가 본인 보유 뱃지 조회 시 200 반환")
        void getMyBadges_authenticated_returnsOwnedOnly() throws Exception {
            final UUID badgeId = UUID.randomUUID();
            final UUID notOwnedBadgeId = UUID.randomUUID();
            final Badge badge = buildBadge(badgeId, "BADGE_001", "첫 수거");
            final Badge notOwnedBadge = buildBadge(notOwnedBadgeId, "BADGE_002", "10회 수거");
            final UserBadge userBadge = buildUserBadge(UUID.randomUUID(), badgeId);
            when(badgeService.getAllWithOwnership(any()))
                    .thenReturn(List.of(
                            new BadgeWithOwnership(badge, userBadge),
                            new BadgeWithOwnership(notOwnedBadge, null)
                    ));

            mockMvc.perform(get("/api/v1/badges/me")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].owned").value(true));
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET / — 인증 사용자지만 보유 뱃지 없으면 owned=false 반환")
        void getAllBadges_authenticatedWithNoBadges_returnsOwnedFalse() throws Exception {
            final UUID badgeId = UUID.randomUUID();
            final Badge badge = buildBadge(badgeId, "BADGE_001", "첫 수거");
            when(badgeService.getAllWithOwnership(any()))
                    .thenReturn(List.of(new BadgeWithOwnership(badge, null)));

            mockMvc.perform(get("/api/v1/badges")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].owned").value(false));
        }

        @Test
        @DisplayName("GET /me — 보유 뱃지 없으면 빈 배열 반환")
        void getMyBadges_noBadges_returnsEmptyArray() throws Exception {
            when(badgeService.getAllWithOwnership(any())).thenReturn(List.of());

            mockMvc.perform(get("/api/v1/badges/me")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        @DisplayName("GET / — 뱃지 마스터 빈 경우 빈 배열 반환")
        void getAllBadges_emptyMaster_returnsEmptyArray() throws Exception {
            when(badgeService.getAllWithOwnership(isNull())).thenReturn(List.of());

            mockMvc.perform(get("/api/v1/badges"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /me — 미인증 시 401 반환")
        void getMyBadges_unauthenticated_returns401() throws Exception {
            mockMvc.perform(get("/api/v1/badges/me"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET / — 서비스 오류 발생 시 500 ProblemDetail 반환")
        void getAllBadges_serviceError_returns500() throws Exception {
            doThrow(new RuntimeException("DB 연결 오류")).when(badgeService).getAllWithOwnership(any());

            mockMvc.perform(get("/api/v1/badges"))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.status").value(500));
        }

        @Test
        @DisplayName("GET /me — 서비스 오류 발생 시 500 ProblemDetail 반환")
        void getMyBadges_serviceError_returns500() throws Exception {
            doThrow(new RuntimeException("서비스 오류")).when(badgeService).getAllWithOwnership(any());

            mockMvc.perform(get("/api/v1/badges/me")
                            .with(authentication(userAuth())))
                    .andExpect(status().isInternalServerError());
        }
    }

    private static Badge buildBadge(final UUID id, final String code, final String title) {
        return Badge.builder()
                .id(id)
                .code(code)
                .title(title)
                .description("뱃지 설명")
                .pointThreshold(100)
                .build();
    }

    private static UserBadge buildUserBadge(final UUID id, final UUID badgeId) {
        return UserBadge.builder()
                .id(id)
                .userId(UUID.randomUUID())
                .badgeId(badgeId)
                .build();
    }
}
