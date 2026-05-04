package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.ParticipationService;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link ParticipationController} QR 인증 endpoint contract 고정 테스트.
 *
 * <p>QR verify 요청 body가 {@code {"qrToken":"..."}} 단일 필드임을 고정하고,
 * 만료 레이드 QR 인증 시 410 Gone + {@code ENG_015} 응답을 고정한다.</p>
 *
 * @since 2026-05-03
 */
@WebMvcTest(
        controllers = ParticipationController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class})
class ParticipationControllerContractTest {

    private static final String PARTICIPATION_ID = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
    private static final UUID PARTICIPATION_UUID = UUID.fromString(PARTICIPATION_ID);
    private static final UUID USER_ID = UUID.fromString("10000000-0000-0000-0000-000000000002");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ParticipationService participationService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    // -----------------------------------------------------------------------
    // 공통 픽스처 헬퍼
    // -----------------------------------------------------------------------

    private static UserAuthentication userAuth() {
        final UserPrincipal principal = new UserPrincipal(USER_ID, "USER", "ACTIVE", null);
        return new UserAuthentication(principal);
    }

    private static ParticipationResponse stubVerifiedResponse() {
        return new ParticipationResponse(
                PARTICIPATION_UUID,
                UUID.randomUUID(),
                USER_ID,
                new ParticipationResponse.UserSummary(USER_ID, "REGISTERED", "USER", "tester"),
                ActorState.REGISTERED,
                ParticipationStatus.VERIFIED,
                OffsetDateTime.parse("2026-05-01T09:00:00Z"),
                OffsetDateTime.parse("2026-05-01T09:30:00Z"),
                null,
                null
        );
    }

    // -----------------------------------------------------------------------
    // QR verify body — verifiedAt 부재 contract
    // -----------------------------------------------------------------------

    /**
     * QR verify 요청 body에 verifiedAt 필드가 없고 qrToken 단일 필드임을 고정한다.
     */
    @Nested
    @DisplayName("PATCH /{participationId}/verify — QR verify body contract")
    class QrVerifyBodyContract {

        @Test
        @DisplayName("qrToken 단일 필드 요청은 200 응답과 VERIFIED 상태를 반환한다")
        void PATCH_verify_qrToken_단일_필드_요청은_200_VERIFIED() throws Exception {
            // Given — body에 verifiedAt 없이 qrToken 만 포함
            given(participationService.verify(eq(PARTICIPATION_UUID), any(), eq(USER_ID)))
                    .willReturn(stubVerifiedResponse());

            // When & Then
            mockMvc.perform(patch("/api/v1/participations/{participationId}/verify", PARTICIPATION_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"qrToken\":\"valid-qr-token\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("VERIFIED"));
        }

        @Test
        @DisplayName("qrToken 누락 시 400 COMMON_003 envelope을 반환한다")
        void PATCH_verify_qrToken_누락은_400_COMMON_003() throws Exception {
            // When & Then — qrToken 필드 없이 빈 body
            mockMvc.perform(patch("/api/v1/participations/{participationId}/verify", PARTICIPATION_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_003"));
        }
    }

    // -----------------------------------------------------------------------
    // 만료 레이드 QR 인증 — 410 Gone (ENG_015) 고정
    // -----------------------------------------------------------------------

    /**
     * 만료된 레이드에 QR 인증을 시도할 때 410 Gone + {@code ENG_015} 응답을 고정한다.
     */
    @Nested
    @DisplayName("만료 레이드 QR 인증 오류 contract")
    class ExpiredRaidQrVerifyContract {

        @Test
        @DisplayName("만료 레이드에 QR 인증 시 410 Gone + ENG_015 envelope을 반환한다")
        void PATCH_verify_만료_레이드는_410_ENG_015() throws Exception {
            // Given
            given(participationService.verify(eq(PARTICIPATION_UUID), any(), eq(USER_ID)))
                    .willThrow(new BusinessException(EngagementErrorCode.RAID_EXPIRED));

            // When & Then
            mockMvc.perform(patch("/api/v1/participations/{participationId}/verify", PARTICIPATION_ID)
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"qrToken\":\"valid-qr-token\"}"))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.code").value("ENG_015"));
        }
    }
}
