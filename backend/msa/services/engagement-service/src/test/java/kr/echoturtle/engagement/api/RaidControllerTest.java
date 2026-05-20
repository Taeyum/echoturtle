package kr.echoturtle.engagement.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.application.dto.HostQrSessionResponse;
import kr.echoturtle.engagement.api.dto.RaidRequest;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.RaidQueryService;
import kr.echoturtle.engagement.application.RaidService;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.domain.ActorState;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RaidController 슬라이스 테스트.
 *
 * <p>{@link EngagementExceptionHandler} 를 @Import 하여 ProblemDetail 핸들링을 활성화한다.
 * {@link UserAuthentication} 을 통해 {@link UserPrincipal} 을 SecurityContext 에 주입한다.</p>
 *
 * <p>신규 lifecycle 표준 경로 ({@code /activation}, {@code /completion}, {@code /cancellation-requests}) 와
 * deprecated alias ({@code /start}, {@code /complete}, {@code DELETE /{raidId}}) 의
 * Deprecation 헤더 및 RFC 9457 ProblemDetail 응답을 검증한다.</p>
 */
@WebMvcTest(RaidController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        RaidControllerTest.ClockConfig.class})
@DisplayName("RaidController 슬라이스 테스트")
class RaidControllerTest {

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
                new UserPrincipal(UUID.randomUUID(), "USER", "ACTIVE", null));
    }

    private static UserAuthentication adminAuth() {
        return new UserAuthentication(
                new UserPrincipal(UUID.randomUUID(), "ADMIN", "ACTIVE", null));
    }

    // ─── Happy Path ────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Happy: 정상 시나리오")
    class HappyPath {

        @Test
        @DisplayName("GET /{raidId} — 인증 사용자가 레이드 단건 조회 시 200 + currentParticipants 반환")
        void getRaid_exists_returns200() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED);
            when(raidService.findById(raidId)).thenReturn(raid);
            when(raidQueryService.countParticipants(raidId)).thenReturn(3L);

            mockMvc.perform(get("/api/v1/raids/{raidId}", raidId)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.raidType").value("CITIZEN"))
                    .andExpect(jsonPath("$.status").value("SCHEDULED"))
                    .andExpect(jsonPath("$.currentParticipants").value(3));
        }

        @Test
        @DisplayName("GET /{raidId} — 활성 참여자 0명이면 currentParticipants=0 반환")
        void getRaid_zeroParticipants_returns0() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.SCHEDULED);
            when(raidService.findById(raidId)).thenReturn(raid);
            when(raidQueryService.countParticipants(raidId)).thenReturn(0L);

            mockMvc.perform(get("/api/v1/raids/{raidId}", raidId)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.currentParticipants").value(0));
        }

        @Test
        @DisplayName("POST /citizen — 인증 사용자가 시민 레이드 생성 시 201 반환")
        void createCitizenRaid_authenticated_returns201() throws Exception {
            final Raid raid = buildRaid(UUID.randomUUID(), RaidType.CITIZEN, RaidStatus.SCHEDULED);
            when(raidService.createCitizenRaid(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(ActorState.class)))
                    .thenReturn(raid);

            final RaidRequest.Create request = new RaidRequest.Create(
                    "제목", null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1), null);

            mockMvc.perform(post("/api/v1/raids/citizen")
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.raidType").value("CITIZEN"))
                    .andExpect(jsonPath("$.currentParticipants").value(1));
        }

        @Test
        @DisplayName("POST /official — ADMIN 역할로 공식 레이드 생성 시 201 반환")
        void createOfficialRaid_adminRole_returns201() throws Exception {
            final Raid raid = buildRaid(UUID.randomUUID(), RaidType.OFFICIAL, RaidStatus.SCHEDULED);
            when(raidService.createOfficialRaid(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(raid);

            final RaidRequest.Create request = new RaidRequest.Create(
                    "공식 레이드", null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1), null);

            mockMvc.perform(post("/api/v1/raids/official")
                            .with(csrf())
                            .with(authentication(adminAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.raidType").value("OFFICIAL"));
        }

        @Test
        @DisplayName("POST /{raidId}/start — 레이드 활성화 시 200 반환")
        void startRaid_validOwner_returns200() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final Raid raid = buildRaid(raidId, RaidType.CITIZEN, RaidStatus.ACTIVE);
            when(raidService.activateRaid(eq(raidId), any())).thenReturn(raid);

            mockMvc.perform(post("/api/v1/raids/{raidId}/start", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("ACTIVE"));
        }

        @Test
        @DisplayName("DELETE /{raidId} — 레이드 취소 시 204 반환")
        void cancelRaid_validOwner_returns204() throws Exception {
            final UUID raidId = UUID.randomUUID();

            mockMvc.perform(delete("/api/v1/raids/{raidId}", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isNoContent());
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("GET /official — 공식 레이드 목록 페이지 조회 200 반환")
        void listOfficialRaids_returns200() throws Exception {
            when(raidService.findByType(eq(RaidType.OFFICIAL), any()))
                    .thenReturn(org.springframework.data.domain.Page.empty());

            mockMvc.perform(get("/api/v1/raids/official")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /citizen — 시민 레이드 목록 페이지 조회 200 반환")
        void listCitizenRaids_returns200() throws Exception {
            when(raidService.findByType(eq(RaidType.CITIZEN), any()))
                    .thenReturn(org.springframework.data.domain.Page.empty());

            mockMvc.perform(get("/api/v1/raids/citizen")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("POST /{raidId}/complete — 레이드 완료 처리 시 204 반환")
        void completeRaid_validOwner_returns204() throws Exception {
            final UUID raidId = UUID.randomUUID();

            mockMvc.perform(post("/api/v1/raids/{raidId}/complete", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isNoContent());
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("GET /{raidId} — 존재하지 않는 레이드 조회 시 404 ProblemDetail 반환")
        void getRaid_notFound_returns404() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(raidService.findById(raidId))
                    .thenThrow(new BusinessException(EngagementErrorCode.RAID_NOT_FOUND));

            mockMvc.perform(get("/api/v1/raids/{raidId}", raidId)
                            .with(authentication(userAuth())))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ENG_001"));
        }

        @Test
        @DisplayName("POST /official — USER 역할로 공식 레이드 생성 시 403 반환")
        void createOfficialRaid_withUserRole_returns403() throws Exception {
            final RaidRequest.Create request = new RaidRequest.Create(
                    "공식 레이드", null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1), null);

            mockMvc.perform(post("/api/v1/raids/official")
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("POST /citizen — 미인증 시 401 반환")
        void createCitizenRaid_unauthenticated_returns401() throws Exception {
            final RaidRequest.Create request = new RaidRequest.Create(
                    "제목", null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1), null);

            mockMvc.perform(post("/api/v1/raids/citizen")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("POST /{raidId}/start — 상태 전이 불가 시 422 ProblemDetail 반환")
        void startRaid_invalidState_returns422() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(raidService.activateRaid(eq(raidId), any()))
                    .thenThrow(new BusinessException(EngagementErrorCode.INVALID_RAID_STATE));

            mockMvc.perform(post("/api/v1/raids/{raidId}/start", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code").value("ENG_002"));
        }

        @Test
        @DisplayName("POST /citizen — title 누락 시 400 ProblemDetail + errors 배열 반환")
        void createCitizenRaid_missingTitle_returns400WithErrors() throws Exception {
            final RaidRequest.Create request = new RaidRequest.Create(
                    null, null, null, null, null, null,
                    OffsetDateTime.now().plusDays(1), null);

            mockMvc.perform(post("/api/v1/raids/citizen")
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors").isArray())
                    .andExpect(jsonPath("$.errors[0].field").value("title"));
        }
    }

    // ─── Lifecycle 신규 표준 경로 Happy Path ───────────────────────────────────

    @Nested
    @DisplayName("Happy: 신규 lifecycle 표준 경로")
    class LifecycleHappy {

        @Test
        @DisplayName("POST /{raidId}/activation — 소유자가 요청 시 201 + HostQrSessionResponse 반환")
        void activateRaid_owner_returns201WithQrSession() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final HostQrSessionResponse qrResponse = new HostQrSessionResponse(
                    "raw-token-abc",
                    "/api/v1/participations/verify?token=raw-token-abc",
                    Instant.now().plusSeconds(600));
            doReturn(qrResponse).when(raidService).activate(any(), any());

            mockMvc.perform(post("/api/v1/raids/{raidId}/activation", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.qrToken").value("raw-token-abc"))
                    .andExpect(jsonPath("$.hostQrUrl").isString())
                    .andExpect(jsonPath("$.expiresAt").isNotEmpty());
        }

        @Test
        @DisplayName("POST /{raidId}/activation — ADMIN 역할 요청 시 201 반환")
        void activateRaid_admin_returns201() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final HostQrSessionResponse qrResponse = new HostQrSessionResponse(
                    "admin-token",
                    "/api/v1/participations/verify?token=admin-token",
                    Instant.now().plusSeconds(600));
            doReturn(qrResponse).when(raidService).activate(any(), any());

            mockMvc.perform(post("/api/v1/raids/{raidId}/activation", raidId)
                            .with(csrf())
                            .with(authentication(adminAuth())))
                    .andExpect(status().isCreated());
        }

        @Test
        @DisplayName("POST /{raidId}/completion — 소유자가 요청 시 204 No Content 반환")
        void completeRaidV2_owner_returns204() throws Exception {
            final UUID raidId = UUID.randomUUID();
            doNothing().when(raidService).complete(any(), any());

            mockMvc.perform(post("/api/v1/raids/{raidId}/completion", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("POST /{raidId}/cancellation-requests — 소유자가 요청 시 204 No Content 반환")
        void requestCancellation_owner_returns204() throws Exception {
            final UUID raidId = UUID.randomUUID();
            doNothing().when(raidService).requestCancellation(any(), any());

            mockMvc.perform(post("/api/v1/raids/{raidId}/cancellation-requests", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isNoContent());
        }
    }

    // ─── Lifecycle deprecated alias 헤더 검증 ────────────────────────────────

    @Nested
    @DisplayName("Edge: lifecycle deprecated alias Deprecation 헤더 검증")
    class LifecycleDeprecatedAliasEdge {

        @Test
        @DisplayName("POST /{raidId}/start — 200 + Deprecation + Sunset 헤더 + successor Link 헤더")
        void startAlias_returns200WithDeprecationHeader() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(raidService.activateRaid(any(), any()))
                    .thenReturn(buildRaid(raidId, RaidType.CITIZEN, RaidStatus.ACTIVE));

            mockMvc.perform(post("/api/v1/raids/{raidId}/start", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Deprecation", "true"))
                    .andExpect(header().string("Sunset", "Fri, 15 Aug 2026 00:00:00 GMT"))
                    .andExpect(header().string("Link",
                            "<" + "/api/v1/raids/" + raidId + "/activation>; rel=\"successor-version\""));
        }

        @Test
        @DisplayName("POST /{raidId}/complete — 204 + Deprecation + Sunset 헤더")
        void completeAlias_returns204WithDeprecationHeader() throws Exception {
            final UUID raidId = UUID.randomUUID();

            mockMvc.perform(post("/api/v1/raids/{raidId}/complete", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isNoContent())
                    .andExpect(header().string("Deprecation", "true"))
                    .andExpect(header().string("Sunset", "Fri, 15 Aug 2026 00:00:00 GMT"));
        }

        @Test
        @DisplayName("DELETE /{raidId} — 204 + Deprecation + Sunset 헤더")
        void deleteAlias_returns204WithDeprecationHeader() throws Exception {
            final UUID raidId = UUID.randomUUID();

            mockMvc.perform(delete("/api/v1/raids/{raidId}", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isNoContent())
                    .andExpect(header().string("Deprecation", "true"))
                    .andExpect(header().string("Sunset", "Fri, 15 Aug 2026 00:00:00 GMT"));
        }
    }

    // ─── Lifecycle ProblemDetail Negative ─────────────────────────────────────

    @Nested
    @DisplayName("Negative: lifecycle 신규 경로 ProblemDetail RFC 9457 검증")
    class LifecycleProblemDetailNegative {

        @Test
        @DisplayName("activation — 미인증 요청 시 401 반환")
        void activation_unauthenticated_returns401() throws Exception {
            final UUID raidId = UUID.randomUUID();

            mockMvc.perform(post("/api/v1/raids/{raidId}/activation", raidId)
                            .with(csrf()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("activation — INVALID_STATE_TRANSITION(ENG_017) 시 400 ProblemDetail 반환")
        void activation_invalidStateTransition_returns400() throws Exception {
            final UUID raidId = UUID.randomUUID();
            doThrow(new BusinessException(EngagementErrorCode.INVALID_STATE_TRANSITION))
                    .when(raidService).activate(any(), any());

            mockMvc.perform(post("/api/v1/raids/{raidId}/activation", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("ENG_017"))
                    .andExpect(jsonPath("$.status").value(400));
        }

        @Test
        @DisplayName("activation — HOST_QR_SESSION_CONFLICT(ENG_020) 시 409 ProblemDetail 반환")
        void activation_hostQrSessionConflict_returns409() throws Exception {
            final UUID raidId = UUID.randomUUID();
            doThrow(new BusinessException(EngagementErrorCode.HOST_QR_SESSION_CONFLICT))
                    .when(raidService).activate(any(), any());

            mockMvc.perform(post("/api/v1/raids/{raidId}/activation", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("ENG_020"))
                    .andExpect(jsonPath("$.status").value(409));
        }

        @Test
        @DisplayName("activation — ACTIVATION_NOT_READY(ENG_013) 시 422 ProblemDetail 반환")
        void activation_notReady_returns422() throws Exception {
            final UUID raidId = UUID.randomUUID();
            doThrow(new BusinessException(EngagementErrorCode.ACTIVATION_NOT_READY))
                    .when(raidService).activate(any(), any());

            mockMvc.perform(post("/api/v1/raids/{raidId}/activation", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code").value("ENG_013"))
                    .andExpect(jsonPath("$.status").value(422));
        }

        @Test
        @DisplayName("activation — RAID_NOT_FOUND(ENG_001) 시 404 ProblemDetail 반환")
        void activation_raidNotFound_returns404() throws Exception {
            final UUID raidId = UUID.randomUUID();
            doThrow(new BusinessException(EngagementErrorCode.RAID_NOT_FOUND))
                    .when(raidService).activate(any(), any());

            mockMvc.perform(post("/api/v1/raids/{raidId}/activation", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ENG_001"))
                    .andExpect(jsonPath("$.status").value(404));
        }

        @Test
        @DisplayName("completion — INVALID_COMPLETION_REQUEST(ENG_019) 시 400 ProblemDetail 반환")
        void completion_invalidState_returns400() throws Exception {
            final UUID raidId = UUID.randomUUID();
            doThrow(new BusinessException(EngagementErrorCode.INVALID_COMPLETION_REQUEST))
                    .when(raidService).complete(any(), any());

            mockMvc.perform(post("/api/v1/raids/{raidId}/completion", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("ENG_019"))
                    .andExpect(jsonPath("$.status").value(400));
        }

        @Test
        @DisplayName("cancellation-requests — INVALID_CANCELLATION_REQUEST(ENG_018) 시 400 ProblemDetail 반환")
        void cancellationRequests_invalidState_returns400() throws Exception {
            final UUID raidId = UUID.randomUUID();
            doThrow(new BusinessException(EngagementErrorCode.INVALID_CANCELLATION_REQUEST))
                    .when(raidService).requestCancellation(any(), any());

            mockMvc.perform(post("/api/v1/raids/{raidId}/cancellation-requests", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("ENG_018"))
                    .andExpect(jsonPath("$.status").value(400));
        }
    }

    private static Raid buildRaid(final UUID id, final RaidType type, final RaidStatus status) {
        final Raid raid = Raid.builder()
                .id(id)
                .raidType(type)
                .creatorId(UUID.randomUUID())
                .status(RaidStatus.SCHEDULED)
                .title("테스트 레이드")
                .description("설명")
                .capacity(30)
                .scheduledAt(OffsetDateTime.now().plusDays(1))
                .endAt(OffsetDateTime.now().plusDays(1).plusHours(3))
                .build();
        if (status == RaidStatus.ACTIVE) {
            raid.activate(OffsetDateTime.now());
        } else if (status == RaidStatus.COMPLETED) {
            raid.activate(OffsetDateTime.now().minusHours(2));
            raid.complete(OffsetDateTime.now().minusHours(1));
        }
        return raid;
    }
}
