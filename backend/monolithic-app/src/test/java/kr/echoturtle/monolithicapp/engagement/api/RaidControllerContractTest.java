package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.engagement.application.RaidAuthorization;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.engagement.api.RaidActorResolver;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.HomeService;
import kr.echoturtle.monolithicapp.engagement.application.RaidLifecycleService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionMetaResponse;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionResponse;
import kr.echoturtle.monolithicapp.engagement.dto.PageResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidResponse;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link RaidController} 핵심 흐름 contract 고정 테스트.
 *
 * <p>RaidType·RaidStatus enum이 UPPER_SNAKE_CASE로 직렬화됨을 고정하고,
 * PageResponse의 {@code content + page} 래퍼 구조, 시민 레이드 생성 201 응답,
 * cancellation-requests 204 응답, validation 400 envelope 구조를 고정한다.</p>
 *
 * @since 2026-04-26
 */
@WebMvcTest(
        controllers = RaidController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class,
        RaidAuthorization.class, RaidActorResolver.class})
class RaidControllerContractTest {

    private static final String RAID_ID = "33333333-3333-3333-3333-333333333333";
    private static final UUID RAID_UUID = UUID.fromString(RAID_ID);
    private static final UUID USER_ID = UUID.fromString("10000000-0000-0000-0000-000000000002");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RaidLifecycleService raidLifecycleService;

    @MockitoBean
    private HomeService homeService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    // -----------------------------------------------------------------------
    // 공통 픽스처 헬퍼
    // -----------------------------------------------------------------------

    private static UserAuthentication userAuth() {
        final UserPrincipal principal = new UserPrincipal(USER_ID, "USER", "ACTIVE", null);
        return new UserAuthentication(principal);
    }

    private static RaidResponse stubOfficialRaid() {
        return new RaidResponse(
                RAID_UUID, RaidType.OFFICIAL, RaidStatus.ACTIVE,
                "공식 레이드 제목", "설명", "공원", 37.5, 127.0,
                50, 10,
                OffsetDateTime.parse("2026-05-01T09:00:00Z"),
                OffsetDateTime.parse("2026-05-01T10:00:00Z"),
                OffsetDateTime.parse("2026-05-01T12:00:00Z"),
                null, null, null,
                false
        );
    }

    private static RaidResponse stubCitizenRaid() {
        return new RaidResponse(
                RAID_UUID, RaidType.CITIZEN, RaidStatus.SCHEDULED,
                "시민 레이드 제목", "시민 설명", "광장", 37.6, 127.1,
                20, 0,
                OffsetDateTime.parse("2027-05-01T09:00:00Z"),
                null, null, null,
                USER_ID, "닉네임샘플",
                false
        );
    }

    // -----------------------------------------------------------------------
    // enum 직렬화 — UPPER_SNAKE_CASE 고정
    // -----------------------------------------------------------------------

    /**
     * RaidType·RaidStatus enum이 UPPER_SNAKE 형식으로 직렬화됨을 고정한다.
     */
    @Nested
    @DisplayName("enum 직렬화 — UPPER_SNAKE_CASE contract")
    class EnumSerializationContract {

        @Test
        @DisplayName("GET official raids 응답의 type 필드는 OFFICIAL (UPPER_SNAKE) 이다")
        void GET_official_raids_응답_type_필드는_OFFICIAL_UPPER_SNAKE() throws Exception {
            // Given
            final PageResponse<RaidResponse> page = new PageResponse<>(
                    List.of(stubOfficialRaid()),
                    new PageResponse.PageMeta(0, 20, 1L, 1)
            );
            given(raidLifecycleService.findByType(eq(RaidType.OFFICIAL), any()))
                    .willReturn(page);

            // When & Then
            mockMvc.perform(get("/api/v1/raids/official")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].type").value("OFFICIAL"));
        }

        @Test
        @DisplayName("GET official raids 응답의 status 필드는 ACTIVE (UPPER_SNAKE) 이다")
        void GET_active_official_raid_status_필드는_ACTIVE_UPPER_SNAKE() throws Exception {
            // Given
            final PageResponse<RaidResponse> page = new PageResponse<>(
                    List.of(stubOfficialRaid()),
                    new PageResponse.PageMeta(0, 20, 1L, 1)
            );
            given(raidLifecycleService.findByType(eq(RaidType.OFFICIAL), any()))
                    .willReturn(page);

            // When & Then
            mockMvc.perform(get("/api/v1/raids/official")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].status").value("ACTIVE"));
        }

        @Test
        @DisplayName("GET citizen raids 응답의 type 필드는 CITIZEN (UPPER_SNAKE) 이다")
        void GET_citizen_raids_응답_type_필드는_CITIZEN_UPPER_SNAKE() throws Exception {
            // Given
            final PageResponse<RaidResponse> page = new PageResponse<>(
                    List.of(stubCitizenRaid()),
                    new PageResponse.PageMeta(0, 20, 1L, 1)
            );
            given(raidLifecycleService.findByType(eq(RaidType.CITIZEN), any()))
                    .willReturn(page);

            // When & Then
            mockMvc.perform(get("/api/v1/raids/citizen")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].type").value("CITIZEN"));
        }
    }

    // -----------------------------------------------------------------------
    // PageResponse 래퍼 구조 고정
    // -----------------------------------------------------------------------

    /**
     * PageResponse의 {@code content} 배열과 {@code page} 메타 객체 구조를 고정한다.
     */
    @Nested
    @DisplayName("PageResponse 래퍼 구조 contract")
    class PageResponseStructureContract {

        @Test
        @DisplayName("GET official raids 응답은 content 배열과 page 객체를 포함한다")
        void PageResponse_wrapper는_content_plus_page_object() throws Exception {
            // Given
            final PageResponse<RaidResponse> page = new PageResponse<>(
                    List.of(stubOfficialRaid()),
                    new PageResponse.PageMeta(0, 20, 1L, 1)
            );
            given(raidLifecycleService.findByType(eq(RaidType.OFFICIAL), any()))
                    .willReturn(page);

            // When & Then
            mockMvc.perform(get("/api/v1/raids/official")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content").isArray())
                    .andExpect(jsonPath("$.page.number").isNumber())
                    .andExpect(jsonPath("$.page.size").isNumber())
                    .andExpect(jsonPath("$.page.totalElements").isNumber())
                    .andExpect(jsonPath("$.page.totalPages").isNumber());
        }
    }

    // -----------------------------------------------------------------------
    // POST 시민 레이드 생성 — 201 & validation 400
    // -----------------------------------------------------------------------

    /**
     * POST 시민 레이드 생성 201 응답과 validation 400 envelope을 고정한다.
     */
    @Nested
    @DisplayName("POST /api/v1/raids — 시민 레이드 생성 contract")
    class CreateCitizenRaidContract {

        @Test
        @DisplayName("POST 시민 레이드 생성 성공 시 201 응답과 raidId가 존재한다")
        void POST_citizen_raid_생성_성공_시_201() throws Exception {
            // Given
            given(raidLifecycleService.createCitizenRaid(any(), any()))
                    .willReturn(stubCitizenRaid());

            // When & Then
            mockMvc.perform(post("/api/v1/raids")
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"내 레이드\",\"scheduledAt\":\"2027-06-01T10:00:00Z\","
                                    + "\"endAt\":\"2027-06-01T12:00:00Z\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.raidId").isString())
                    .andExpect(jsonPath("$.type").value("CITIZEN"));
        }

        @Test
        @DisplayName("POST 시민 레이드 title 누락 시 400 COMMON_003 envelope을 반환한다")
        void POST_citizen_raids_validation_실패는_400_COMMON_003_envelope() throws Exception {
            // When & Then — title 필드 누락
            mockMvc.perform(post("/api/v1/raids")
                            .with(authentication(userAuth()))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"scheduledAt\":\"2027-06-01T10:00:00Z\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COMMON_003"))
                    .andExpect(jsonPath("$.errors").isArray());
        }
    }

    // -----------------------------------------------------------------------
    // POST cancellation-requests — 204
    // -----------------------------------------------------------------------

    /**
     * POST cancellation-requests 204 응답을 고정한다.
     */
    @Nested
    @DisplayName("POST /{raidId}/cancellation-requests — 204 응답 고정")
    class CancellationRequestContract {

        @Test
        @DisplayName("POST cancellation-requests는 204 NoContent를 반환한다")
        void POST_cancellation_requests는_204_Accepted() throws Exception {
            // Given
            willDoNothing().given(raidLifecycleService).cancelRaid(eq(RAID_UUID), any());

            // When & Then
            mockMvc.perform(post("/api/v1/raids/{raidId}/cancellation-requests", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("GET 단건 조회 응답에 raidId 필드가 존재한다")
        void GET_단건_조회_응답에_raidId_존재() throws Exception {
            // Given
            given(raidLifecycleService.findById(RAID_UUID))
                    .willReturn(stubOfficialRaid());

            // When & Then
            mockMvc.perform(get("/api/v1/raids/{raidId}", RAID_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(RAID_ID))
                    .andExpect(jsonPath("$.type").isString())
                    .andExpect(jsonPath("$.status").isString());
        }
    }

    // -----------------------------------------------------------------------
    // expired 필드 contract
    // -----------------------------------------------------------------------

    /**
     * GET 단건 응답에 expired 필드(boolean)가 노출됨을 고정한다.
     */
    @Nested
    @DisplayName("expired 필드 contract")
    class ExpiredFieldContract {

        @Test
        @DisplayName("GET 단건 응답에 expired 필드(boolean)가 노출된다")
        void GET_단건_응답_expired_필드_노출() throws Exception {
            // Given
            given(raidLifecycleService.findById(RAID_UUID)).willReturn(stubCitizenRaid());

            // When & Then
            mockMvc.perform(get("/api/v1/raids/{raidId}", RAID_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.expired").value(false));
        }

        @Test
        @DisplayName("GET 목록 응답의 각 항목에 expired 필드가 존재한다")
        void GET_목록_응답_항목에_expired_필드_존재() throws Exception {
            // Given
            final PageResponse<RaidResponse> page = new PageResponse<>(
                    List.of(stubCitizenRaid()),
                    new PageResponse.PageMeta(0, 20, 1L, 1)
            );
            given(raidLifecycleService.findByType(eq(RaidType.CITIZEN), any()))
                    .willReturn(page);

            // When & Then
            mockMvc.perform(get("/api/v1/raids/citizen")
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].expired").isBoolean());
        }
    }

    @Nested
    @DisplayName("GET /{raidId}/host-qr — raw token 미포함 contract")
    class HostQrContract {

        @Test
        @DisplayName("POST activation response includes qrToken and expiresAt")
        void POST_activation_response_includesQrTokenAndExpiresAt() throws Exception {
            given(raidLifecycleService.activateRaid(eq(RAID_UUID), any()))
                    .willReturn(new HostQrSessionResponse(
                            RAID_UUID,
                            "ACTIVE",
                            "raw-qr-token",
                            OffsetDateTime.parse("2026-05-02T01:00:00Z"),
                            OffsetDateTime.parse("2026-05-02T01:30:00Z")
                    ));

            mockMvc.perform(post("/api/v1/raids/{raidId}/activation", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(RAID_ID))
                    .andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.qrToken").value("raw-qr-token"))
                    .andExpect(jsonPath("$.issuedAt").exists())
                    .andExpect(jsonPath("$.expiresAt").exists());
        }

        @Test
        @DisplayName("POST host-qr reissue response includes qrToken and expiresAt")
        void POST_host_qr_reissue_response_includesQrTokenAndExpiresAt() throws Exception {
            given(raidLifecycleService.reissueActiveQrToken(eq(RAID_UUID), any()))
                    .willReturn(new HostQrSessionResponse(
                            RAID_UUID,
                            "ACTIVE",
                            "reissued-raw-qr-token",
                            OffsetDateTime.parse("2026-05-02T02:00:00Z"),
                            OffsetDateTime.parse("2026-05-02T02:30:00Z")
                    ));

            mockMvc.perform(post("/api/v1/raids/{raidId}/host-qr/reissue", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(RAID_ID))
                    .andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.qrToken").value("reissued-raw-qr-token"))
                    .andExpect(jsonPath("$.issuedAt").exists())
                    .andExpect(jsonPath("$.expiresAt").exists());
        }

        @Test
        @DisplayName("GET host-qr 응답에는 qrToken 필드가 없다")
        void GET_host_qr_response_doesNotExposeQrToken() throws Exception {
            given(raidLifecycleService.getHostQrSession(eq(RAID_UUID), any()))
                    .willReturn(new HostQrSessionMetaResponse(
                            RAID_UUID,
                            "ACTIVE",
                            OffsetDateTime.parse("2026-05-02T01:00:00Z"),
                            OffsetDateTime.parse("2026-05-02T01:30:00Z")
                    ));

            mockMvc.perform(get("/api/v1/raids/{raidId}/host-qr", RAID_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(RAID_ID))
                    .andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.issuedAt").exists())
                    .andExpect(jsonPath("$.expiresAt").exists())
                    .andExpect(jsonPath("$.qrToken").doesNotExist());
        }
    }

    // -----------------------------------------------------------------------
    // 만료 레이드 응답 고정 — 410 Gone (ENG_015) / 422 (ENG_016)
    // -----------------------------------------------------------------------

    /**
     * 만료된 레이드에 대한 Command API 호출이 올바른 오류 응답을 반환함을 고정한다.
     *
     * <p>{@code status=ACTIVE} + {@code endAt <= now} 인 transient 만료 상태에서
     * GET 단건 조회는 410 Gone + {@code ENG_015}, 호스트 QR 메타 조회는 422 + {@code ENG_016}을 반환한다.</p>
     */
    @Nested
    @DisplayName("만료 레이드 오류 응답 contract")
    class ExpiredRaidErrorContract {

        @Test
        @DisplayName("GET 단건 조회 시 만료 레이드는 410 Gone + ENG_015 envelope을 반환한다")
        void GET_단건_만료_레이드는_410_ENG_015() throws Exception {
            // Given
            given(raidLifecycleService.findById(RAID_UUID))
                    .willThrow(new BusinessException(EngagementErrorCode.RAID_EXPIRED));

            // When & Then
            mockMvc.perform(get("/api/v1/raids/{raidId}", RAID_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.code").value("ENG_015"));
        }

        @Test
        @DisplayName("GET host-qr 조회 시 만료 QR 메타는 422 + ENG_016 envelope을 반환한다")
        void GET_host_qr_만료_메타는_422_ENG_016() throws Exception {
            // Given
            given(raidLifecycleService.getHostQrSession(eq(RAID_UUID), any()))
                    .willThrow(new BusinessException(EngagementErrorCode.HOST_QR_RELOAD_REQUIRED));

            // When & Then
            mockMvc.perform(get("/api/v1/raids/{raidId}/host-qr", RAID_ID)
                            .with(authentication(userAuth())))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code").value("ENG_016"));
        }

        @Test
        @DisplayName("POST activation 시 만료 레이드는 410 Gone + ENG_015 envelope을 반환한다")
        void POST_activation_만료_레이드는_410_ENG_015() throws Exception {
            // Given
            given(raidLifecycleService.activateRaid(eq(RAID_UUID), any()))
                    .willThrow(new BusinessException(EngagementErrorCode.RAID_EXPIRED));

            // When & Then
            mockMvc.perform(post("/api/v1/raids/{raidId}/activation", RAID_ID)
                            .with(authentication(userAuth()))
                            .with(csrf()))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.code").value("ENG_015"));
        }
    }
}
