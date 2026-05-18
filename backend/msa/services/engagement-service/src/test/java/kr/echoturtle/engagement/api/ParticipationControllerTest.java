package kr.echoturtle.engagement.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import kr.echoturtle.common.web.BusinessException;
import kr.echoturtle.common.web.ProblemDetailFactory;
import kr.echoturtle.engagement.api.dto.ParticipationRequest;
import kr.echoturtle.engagement.api.error.EngagementExceptionHandler;
import kr.echoturtle.engagement.application.ParticipationService;
import kr.echoturtle.engagement.config.SecurityConfig;
import kr.echoturtle.engagement.domain.ActorState;
import kr.echoturtle.engagement.domain.EngagementParticipation;
import kr.echoturtle.engagement.domain.ParticipationStatus;
import kr.echoturtle.engagement.error.EngagementErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ParticipationController 슬라이스 테스트.
 *
 * <p>{@link EngagementExceptionHandler} 를 @Import 하여 ProblemDetail 핸들링을 활성화한다.
 * {@link UserAuthentication} 을 통해 {@link UserPrincipal} 을 SecurityContext 에 주입한다.</p>
 */
@WebMvcTest(ParticipationController.class)
@Import({EngagementExceptionHandler.class, ProblemDetailFactory.class, SecurityConfig.class,
        ParticipationControllerTest.ClockConfig.class})
@DisplayName("ParticipationController 슬라이스 테스트")
class ParticipationControllerTest {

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
    ParticipationService participationService;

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
        @DisplayName("POST / — 인증 사용자가 참여 신청 시 201 반환")
        void apply_authenticated_returns201() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final EngagementParticipation participation = buildParticipation(UUID.randomUUID(), raidId);
            when(participationService.apply(eq(raidId), any(), any())).thenReturn(participation);

            mockMvc.perform(post("/api/v1/raids/{raidId}/participations", raidId)
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.status").value("APPLIED"));
        }

        @Test
        @DisplayName("DELETE /{participationId} — 인증 사용자가 참여 취소 시 204 반환")
        void cancel_authenticated_returns204() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final UUID participationId = UUID.randomUUID();

            mockMvc.perform(delete("/api/v1/raids/{raidId}/participations/{participationId}", raidId, participationId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("POST /verify — 유효 QR 토큰으로 참여 인증 시 200 반환")
        void verify_validToken_returns200() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final EngagementParticipation participation = buildParticipation(UUID.randomUUID(), raidId);
            when(participationService.markVerified(eq(raidId), any(), eq("valid-token-hash"), any()))
                    .thenReturn(participation);

            final ParticipationRequest.Verify request = new ParticipationRequest.Verify("valid-token-hash");

            mockMvc.perform(post("/api/v1/raids/{raidId}/participations/verify", raidId)
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()));
        }

        @Test
        @DisplayName("POST /complete-all — ADMIN 역할로 전체 완료 처리 시 204 반환")
        void completeAll_adminRole_returns204() throws Exception {
            final UUID raidId = UUID.randomUUID();

            mockMvc.perform(post("/api/v1/raids/{raidId}/participations/complete-all", raidId)
                            .with(csrf())
                            .with(authentication(adminAuth())))
                    .andExpect(status().isNoContent());
        }
    }

    // ─── Edge Case ─────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Edge: 경계 시나리오")
    class EdgeCase {

        @Test
        @DisplayName("POST / — 취소 후 재신청 시 201 반환")
        void apply_reapply_returns201() throws Exception {
            final UUID raidId = UUID.randomUUID();
            final EngagementParticipation participation = buildParticipation(UUID.randomUUID(), raidId);
            when(participationService.apply(eq(raidId), any(), any())).thenReturn(participation);

            mockMvc.perform(post("/api/v1/raids/{raidId}/participations", raidId)
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isCreated());
        }
    }

    // ─── Negative ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Negative: 오류 시나리오")
    class NegativeCase {

        @Test
        @DisplayName("POST / — 미인증 시 401 반환")
        void apply_unauthenticated_returns401() throws Exception {
            final UUID raidId = UUID.randomUUID();

            mockMvc.perform(post("/api/v1/raids/{raidId}/participations", raidId)
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("POST / — 정원 초과 시 409 ProblemDetail 반환")
        void apply_capacityExceeded_returns409() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(participationService.apply(eq(raidId), any(), any()))
                    .thenThrow(new BusinessException(EngagementErrorCode.CAPACITY_EXCEEDED));

            mockMvc.perform(post("/api/v1/raids/{raidId}/participations", raidId)
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("ENG_PART_002"));
        }

        @Test
        @DisplayName("POST / — 중복 참여 시 409 ProblemDetail 반환")
        void apply_duplicate_returns409() throws Exception {
            final UUID raidId = UUID.randomUUID();
            when(participationService.apply(eq(raidId), any(), any()))
                    .thenThrow(new BusinessException(EngagementErrorCode.DUPLICATE_PARTICIPATION));

            mockMvc.perform(post("/api/v1/raids/{raidId}/participations", raidId)
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("ENG_PART_001"));
        }

        @Test
        @DisplayName("POST /verify — qrTokenHash 누락 시 400 반환")
        void verify_missingTokenHash_returns400() throws Exception {
            final UUID raidId = UUID.randomUUID();

            mockMvc.perform(post("/api/v1/raids/{raidId}/participations/verify", raidId)
                            .with(csrf())
                            .with(authentication(userAuth()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"qrTokenHash\": \"\"}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("POST /complete-all — USER 역할로 요청 시 403 반환")
        void completeAll_userRole_returns403() throws Exception {
            final UUID raidId = UUID.randomUUID();

            mockMvc.perform(post("/api/v1/raids/{raidId}/participations/complete-all", raidId)
                            .with(csrf())
                            .with(authentication(userAuth())))
                    .andExpect(status().isForbidden());
        }
    }

    private static EngagementParticipation buildParticipation(final UUID id, final UUID raidId) {
        return EngagementParticipation.builder()
                .id(id)
                .raidId(raidId)
                .userId(UUID.randomUUID())
                .actorStateAtCreation(ActorState.REGISTERED)
                .build();
    }
}
