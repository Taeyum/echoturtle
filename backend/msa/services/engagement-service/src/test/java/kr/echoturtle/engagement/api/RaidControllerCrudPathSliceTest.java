package kr.echoturtle.engagement.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.dto.CreateRaidRequest;
import kr.echoturtle.engagement.api.dto.RaidResponse;
import kr.echoturtle.engagement.api.dto.UnifiedRaidResponse;
import kr.echoturtle.engagement.api.dto.UpdateRaidRequest;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.RaidQueryService;
import kr.echoturtle.engagement.application.RaidService;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.Raid;
import kr.echoturtle.engagement.domain.RaidStatus;
import kr.echoturtle.engagement.domain.RaidType;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import kr.echoturtle.common.web.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RaidController 신규 CRUD 경로 슬라이스 테스트.
 *
 * <p>신규 표준 경로 ({@code POST /api/v1/raids}, {@code PATCH /api/v1/raids/{raidId}},
 * {@code GET /api/v1/raids/me}) 와 deprecated alias 의 Deprecation 헤더를 검증한다.</p>
 *
 * @since 2026-05-17
 */
@WebMvcTest(RaidController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        RaidControllerCrudPathSliceTest.ClockConfig.class})
@DisplayName("RaidController 신규 CRUD 경로 슬라이스 테스트")
class RaidControllerCrudPathSliceTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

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

    private static UserAuthentication userAuth() {
        return new UserAuthentication(
                new UserPrincipal(UUID.randomUUID(), "USER", "REGISTERED", null));
    }

    private static UserAuthentication adminAuth() {
        return new UserAuthentication(
                new UserPrincipal(UUID.randomUUID(), "ADMIN", "REGISTERED", null));
    }

    // ─── Happy Path: POST /api/v1/raids ────────────────────────────────────────

    @Nested
    @DisplayName("Happy: POST /api/v1/raids — 시민 레이드 생성 표준 경로")
    class CreateRaidHappy {

        @Test
        @DisplayName("USER 역할로 시민 레이드 생성 — 201 + Location 헤더 + UnifiedRaidResponse")
        void createRaid_authenticated_returns201WithLocation() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED);
            final UnifiedRaidResponse unified = buildUnified(raidId);
            when(raidService.createCitizenRaid(any(), any(), any(), isNull(), any(), any(), any(), any(), any(), any(ActorState.class)))
                    .thenReturn(raid);
            when(raidResponseFactory.toUnifiedResponse(eq(raid), eq(1), any()))
                    .thenReturn(unified);

            final CreateRaidRequest req = new CreateRaidRequest(
                    "테스트 레이드", "설명", null, 37.5665, 126.9780, 30,
                    OffsetDateTime.now().plusDays(1),
                    OffsetDateTime.now().plusDays(2)
            );

            mockMvc.perform(post("/api/v1/raids")
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location", "/api/v1/raids/" + raidId))
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.type").value("CITIZEN"));
        }

        @Test
        @DisplayName("ADMIN 역할로 POST /api/v1/raids — 201 반환")
        void createRaid_adminRole_returns201() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED);
            final UnifiedRaidResponse unified = buildUnified(raidId);
            when(raidService.createCitizenRaid(any(), any(), any(), isNull(), any(), any(), any(), any(), any(), any(ActorState.class)))
                    .thenReturn(raid);
            when(raidResponseFactory.toUnifiedResponse(any(), eq(1), any()))
                    .thenReturn(unified);

            final CreateRaidRequest req = new CreateRaidRequest(
                    "관리자 레이드", null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1), null
            );

            mockMvc.perform(post("/api/v1/raids")
                            .with(csrf())
                            .with(authentication(adminAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isCreated());
        }
    }

    // ─── Happy Path: PATCH /api/v1/raids/{raidId} ─────────────────────────────

    @Nested
    @DisplayName("Happy: PATCH /api/v1/raids/{raidId} — 레이드 수정 표준 경로")
    class UpdateRaidHappy {

        @Test
        @DisplayName("USER 역할 소유자가 레이드 수정 — 200 + UnifiedRaidResponse")
        void updateRaid_owner_returns200() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED);
            final UnifiedRaidResponse unified = buildUnified(raidId);
            when(raidService.updateCitizenRaid(eq(raidId), any(), any(), any(), isNull(), any(), any(), any(), any(), any()))
                    .thenReturn(raid);
            when(raidService.countActiveParticipants(raidId)).thenReturn(3L);
            when(raidResponseFactory.toUnifiedResponse(eq(raid), eq(3), any()))
                    .thenReturn(unified);

            final UpdateRaidRequest req = new UpdateRaidRequest(
                    "수정된 제목", null, null, null, null, null, null, null
            );

            mockMvc.perform(patch("/api/v1/raids/{raidId}", raidId)
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()));
        }
    }

    // ─── Happy Path: GET /api/v1/raids/me ─────────────────────────────────────

    @Nested
    @DisplayName("Happy: GET /api/v1/raids/me — 내 레이드 목록 표준 경로")
    class ListMyRaidsHappy {

        @Test
        @DisplayName("인증 사용자가 GET /me — 200 + 페이지 응답")
        void listMyRaids_authenticated_returns200() throws Exception {
            when(raidService.findMyRaids(any(), any())).thenReturn(Page.empty());

            mockMvc.perform(get("/api/v1/raids/me")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").isArray());
        }
    }

    // ─── Edge Case: Deprecated alias ──────────────────────────────────────────

    @Nested
    @DisplayName("Edge: Deprecated alias 경로 헤더 검증")
    class DeprecatedAliasEdge {

        @Test
        @DisplayName("POST /api/v1/raids/citizen — 201 + Deprecation 헤더 포함")
        void createCitizenRaid_deprecatedAlias_returns201WithDeprecationHeader() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED);
            when(raidService.createCitizenRaid(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(raid);

            final kr.echoturtle.engagement.api.dto.RaidRequest.Create req =
                    new kr.echoturtle.engagement.api.dto.RaidRequest.Create(
                            "제목", null, null, null, null, null,
                            OffsetDateTime.now().plusDays(1), null);

            mockMvc.perform(post("/api/v1/raids/citizen")
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Deprecation", "true"))
                    .andExpect(header().string("Sunset", "Fri, 15 Aug 2026 00:00:00 GMT"));
        }

        @Test
        @DisplayName("GET /api/v1/raids/my — 200 + Deprecation 헤더 포함")
        void listMyRaids_deprecatedAlias_returns200WithDeprecationHeader() throws Exception {
            when(raidService.findMyRaids(any(), any())).thenReturn(Page.empty());

            mockMvc.perform(get("/api/v1/raids/my")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Deprecation", "true"));
        }

        @Test
        @DisplayName("PATCH /api/v1/raids/citizen/{raidId} — 200 + Deprecation 헤더 포함")
        void updateCitizenRaid_deprecatedAlias_returns200WithDeprecationHeader() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED);
            when(raidService.updateCitizenRaid(eq(raidId), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(raid);

            final kr.echoturtle.engagement.api.dto.RaidRequest.Update req =
                    new kr.echoturtle.engagement.api.dto.RaidRequest.Update(
                            "수정 제목", null, null, null, null, null, null, null);

            mockMvc.perform(patch("/api/v1/raids/citizen/{raidId}", raidId)
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Deprecation", "true"));
        }
    }

    // ─── Negative Case ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("POST /api/v1/raids — 미인증 요청 401 반환")
        void createRaid_unauthenticated_returns401() throws Exception {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1), null
            );

            mockMvc.perform(post("/api/v1/raids")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("POST /api/v1/raids — title 누락 시 400 + errors 배열")
        void createRaid_missingTitle_returns400WithErrors() throws Exception {
            final CreateRaidRequest req = new CreateRaidRequest(
                    null, null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1), null
            );

            mockMvc.perform(post("/api/v1/raids")
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors").isArray())
                    .andExpect(jsonPath("$.errors[0].field").value("title"));
        }

        @Test
        @DisplayName("POST /api/v1/raids — scheduledAt 누락 시 400")
        void createRaid_missingScheduledAt_returns400() throws Exception {
            final CreateRaidRequest req = new CreateRaidRequest(
                    "제목", null, null, null, null, null, null, null
            );

            mockMvc.perform(post("/api/v1/raids")
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("PATCH /api/v1/raids/{raidId} — 레이드 미존재 시 404 ProblemDetail")
        void updateRaid_notFound_returns404() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(raidService.updateCitizenRaid(eq(raidId), any(), any(), any(), isNull(), any(), any(), any(), any(), any()))
                    .thenThrow(new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

            final UpdateRaidRequest req = new UpdateRaidRequest(
                    "제목", null, null, null, null, null, null, null
            );

            mockMvc.perform(patch("/api/v1/raids/{raidId}", raidId)
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ENG_001"));
        }

        @Test
        @DisplayName("PATCH /api/v1/raids/{raidId} — 소유자 아닌 경우 403 ProblemDetail")
        void updateRaid_forbidden_returns403() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(raidService.updateCitizenRaid(eq(raidId), any(), any(), any(), isNull(), any(), any(), any(), any(), any()))
                    .thenThrow(new BusinessException(EngagementErrorCode.FORBIDDEN));

            final UpdateRaidRequest req = new UpdateRaidRequest(
                    "수정", null, null, null, null, null, null, null
            );

            mockMvc.perform(patch("/api/v1/raids/{raidId}", raidId)
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ENG_003"));
        }

        @Test
        @DisplayName("GET /api/v1/raids/me — 미인증 요청 401 반환")
        void listMyRaids_unauthenticated_returns401() throws Exception {
            mockMvc.perform(get("/api/v1/raids/me"))
                    .andExpect(status().isUnauthorized());
        }
    }

    // ─── helpers ───────────────────────────────────────────────────────────────

    private static Raid buildRaid(final UUID id, final RaidType type, final RaidStatus status) {
        return Raid.builder()
                .id(id)
                .raidType(type)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.SCHEDULED)
                .title("테스트 레이드")
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().plusDays(1))
                .endAt(OffsetDateTime.now().plusDays(1).plusHours(3))
                .build();
    }

    private static UnifiedRaidResponse buildUnified(final UUID raidId) {
        return new UnifiedRaidResponse(
                raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED,
                "테스트 레이드", "설명", null, 37.5665, 126.9780,
                30, 0,
                OffsetDateTime.now().plusDays(1), null, OffsetDateTime.now().plusDays(2),
                null, UUID.randomUUID(), "홍길동", false
        );
    }
}
