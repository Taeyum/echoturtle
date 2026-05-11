package kr.echoturtle.monolithicapp.common.security;

import kr.echoturtle.monolithicapp.auth.application.GuestSessionService;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyConfig;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtKeyProperties;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenIssuer;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenValidator;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.trash.TrashReportType;
import kr.echoturtle.monolithicapp.common.web.CorrelationIdFilter;
import kr.echoturtle.monolithicapp.engagement.api.RaidRecordController;
import kr.echoturtle.monolithicapp.engagement.application.RaidLifecycleService;
import kr.echoturtle.monolithicapp.engagement.application.RaidRecordQueryService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.dto.OfficialRecordDetailResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RecordTrashPhotoCursorResponse;
import kr.echoturtle.monolithicapp.user.application.UserService;
import kr.echoturtle.monolithicapp.user.dto.UserResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code /api/v1/raid-records/official/{raidId}} 및 {@code /api/v1/raid-records/official/{raidId}/trash-photos}
 * 엔드포인트의 SecurityConfig permitAll 보정 및 5-actor RAID_ONLY 가시성 필터링 계약을 검증한다.
 *
 * <p>5-actor 매트릭스:</p>
 * <ul>
 *   <li>anonymous (인증 없음) → 200, RAID_ONLY 제거</li>
 *   <li>GuestPrincipal (GUEST_SESSION 쿠키) → 200, RAID_ONLY 제거</li>
 *   <li>UserPrincipal 비참여자 → 200, RAID_ONLY 제거</li>
 *   <li>UserPrincipal 참여자 → 200, RAID_ONLY 포함</li>
 *   <li>UserPrincipal ADMIN/SUPER_ADMIN → 200, RAID_ONLY 포함</li>
 * </ul>
 *
 * <p>{@link WebMvcTest}를 사용하여 Security 필터 체인과 컨트롤러 레이어만 로드한다.
 * {@link JwtKeyConfig}의 ephemeral RSA 키 자동 생성으로 JWT 발급·검증이 외부 설정 없이 동작한다.
 * DB·MongoDB·Redis·Kafka 인프라 의존이 없어 Docker 없이도 실행 가능하다.</p>
 *
 * @since 2026-05-10
 */
@WebMvcTest(controllers = RaidRecordController.class)
@Import({
        SecurityConfig.class,
        TrustedHeaderStrippingFilter.class,
        FetchMetadataCsrfFilter.class,
        GuestSessionFilter.class,
        JwtAuthFilter.class,
        JwtTokenValidator.class,
        JwtKeyConfig.class,
        JwtTokenIssuer.class,
        CommonAuthenticationEntryPoint.class,
        CommonAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        ProblemDetailFactory.class,
        CorrelationIdFilter.class,
        ClockConfig.class,
        SimpleMeterRegistry.class
})
@DisplayName("record official detail / trash-photos 5-actor security integration test")
class RecordOfficialDetailSecurityIntegrationTest {

    private static final String RAID_ONLY = "RAID_ONLY";
    private static final String PUBLIC = "PUBLIC";
    private static final TrashReportType TEST_TRASH_TYPE = TrashReportType.CIGARETTE;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenIssuer jwtTokenIssuer;

    @MockitoBean
    private RaidRecordQueryService raidRecordQueryService;

    @MockitoBean
    private RaidLifecycleService raidLifecycleService;

    @MockitoBean
    private GuestSessionService guestSessionService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    private UUID raidId;
    private UUID participantUserId;

    /**
     * 각 테스트 전 레이드 ID와 참여자 ID를 초기화하고 서비스 mock 기본 응답을 구성한다.
     */
    @BeforeEach
    void setUp() {
        this.raidId = UUID.randomUUID();
        this.participantUserId = UUID.randomUUID();

        given(this.raidRecordQueryService.findOfficialDetail(any(UUID.class)))
                .willAnswer(inv -> buildOfficialDetailResponse(inv.getArgument(0)));
    }

    @Nested
    @DisplayName("official/{raidId} detail 엔드포인트")
    class OfficialDetailEndpoint {

        @Test
        @DisplayName("anonymous — 인증 없이 200 응답을 반환한다")
        void anonymous_noAuth_returns200() throws Exception {
            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()));
        }

        @Test
        @DisplayName("GuestPrincipal — GUEST_SESSION 쿠키 인증으로 200 응답을 반환한다")
        void guestPrincipal_withGuestSessionCookie_returns200() throws Exception {
            final UUID guestUserId = UUID.randomUUID();
            final UUID guestId = UUID.randomUUID();
            final String cookieValue = "guest-cookie-token";

            given(guestSessionService.resolveGuestId(cookieValue))
                    .willReturn(Optional.of(guestId));
            given(userService.findByGuestId(guestId))
                    .willReturn(Optional.of(buildGuestUserResponse(guestUserId, guestId)));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId)
                            .cookie(new Cookie(GuestSessionFilter.COOKIE_NAME, cookieValue))
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()));
        }

        @Test
        @DisplayName("UserPrincipal 비참여자 — JWT 인증으로 200 응답을 반환한다")
        void userPrincipal_nonParticipant_returns200() throws Exception {
            final UUID nonParticipantId = UUID.randomUUID();
            final String token = jwtTokenIssuer.issueAccess(nonParticipantId, "USER", "ACTIVE", null);

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId)
                            .header("Authorization", "Bearer " + token)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()));
        }

        @Test
        @DisplayName("UserPrincipal 참여자 — JWT 인증으로 200 응답을 반환한다")
        void userPrincipal_participant_returns200() throws Exception {
            final String token = jwtTokenIssuer.issueAccess(participantUserId, "USER", "ACTIVE", null);

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId)
                            .header("Authorization", "Bearer " + token)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()));
        }

        @Test
        @DisplayName("ADMIN — JWT 인증으로 200 응답을 반환한다")
        void userPrincipal_admin_returns200() throws Exception {
            final String token = jwtTokenIssuer.issueAccess(UUID.randomUUID(), "ADMIN", "ACTIVE", null);

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}", raidId)
                            .header("Authorization", "Bearer " + token)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()));
        }
    }

    @Nested
    @DisplayName("official/{raidId}/trash-photos 엔드포인트 — RAID_ONLY 필터 계약")
    class OfficialTrashPhotosEndpoint {

        /**
         * anonymous 요청: requesterId=null, requesterRole=null로 서비스를 호출하며
         * 서비스가 RAID_ONLY 항목을 제거한다. SecurityConfig permitAll 보정으로
         * 401 대신 200을 반환하는지 확인한다.
         */
        @Test
        @DisplayName("anonymous — 인증 없이 200 응답, 서비스 레이어가 RAID_ONLY 항목 제거 계약을 유지한다")
        void anonymous_noAuth_returns200_andFiltersRaidOnly() throws Exception {
            given(raidRecordQueryService.findOfficialTrashPhotos(
                    eq(raidId), eq(TEST_TRASH_TYPE), isNull(), eq(20), isNull(), isNull()
            )).willReturn(buildTrashPhotosResponse(raidId, List.of(
                    buildPhotoItem("photo-public-only", PUBLIC)
            )));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", TEST_TRASH_TYPE.name())
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos").isArray())
                    .andExpect(jsonPath("$.photos.length()").value(1))
                    .andExpect(jsonPath("$.photos[0].visibility").value(PUBLIC));
        }

        /**
         * GuestPrincipal은 {@link UserPrincipal}이 아니므로 컨트롤러에서
         * requesterId=null, requesterRole=null로 서비스를 호출하고 RAID_ONLY 항목이 제거된다.
         */
        @Test
        @DisplayName("GuestPrincipal — GUEST_SESSION 쿠키 인증, 200 응답 반환")
        void guestPrincipal_withGuestSessionCookie_returns200() throws Exception {
            final UUID guestUserId = UUID.randomUUID();
            final UUID guestId = UUID.randomUUID();
            final String cookieValue = "guest-cookie-token-photos";

            given(guestSessionService.resolveGuestId(cookieValue))
                    .willReturn(Optional.of(guestId));
            given(userService.findByGuestId(guestId))
                    .willReturn(Optional.of(buildGuestUserResponse(guestUserId, guestId)));
            given(raidRecordQueryService.findOfficialTrashPhotos(
                    eq(raidId), eq(TEST_TRASH_TYPE), isNull(), eq(20), isNull(), isNull()
            )).willReturn(buildTrashPhotosResponse(raidId, List.of(
                    buildPhotoItem("photo-public-only", PUBLIC)
            )));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", TEST_TRASH_TYPE.name())
                            .cookie(new Cookie(GuestSessionFilter.COOKIE_NAME, cookieValue))
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos.length()").value(1))
                    .andExpect(jsonPath("$.photos[0].visibility").value(PUBLIC));
        }

        @Test
        @DisplayName("UserPrincipal 비참여자 — 서비스가 RAID_ONLY 항목 제거 후 200을 반환한다")
        void userPrincipal_nonParticipant_filtersRaidOnly() throws Exception {
            final UUID nonParticipantId = UUID.randomUUID();
            final String token = jwtTokenIssuer.issueAccess(nonParticipantId, "USER", "ACTIVE", null);

            given(raidRecordQueryService.findOfficialTrashPhotos(
                    eq(raidId), eq(TEST_TRASH_TYPE), isNull(), eq(20), eq(nonParticipantId), eq("USER")
            )).willReturn(buildTrashPhotosResponse(raidId, List.of(
                    buildPhotoItem("photo-public-only", PUBLIC)
            )));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", TEST_TRASH_TYPE.name())
                            .header("Authorization", "Bearer " + token)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos.length()").value(1))
                    .andExpect(jsonPath("$.photos[0].visibility").value(PUBLIC));
        }

        @Test
        @DisplayName("UserPrincipal 참여자 — 서비스가 RAID_ONLY 항목 포함 후 200을 반환한다")
        void userPrincipal_participant_includesRaidOnly() throws Exception {
            final String token = jwtTokenIssuer.issueAccess(participantUserId, "USER", "ACTIVE", null);

            given(raidRecordQueryService.findOfficialTrashPhotos(
                    eq(raidId), eq(TEST_TRASH_TYPE), isNull(), eq(20), eq(participantUserId), eq("USER")
            )).willReturn(buildTrashPhotosResponse(raidId, List.of(
                    buildPhotoItem("photo-public-01", PUBLIC),
                    buildPhotoItem("photo-raid-01", RAID_ONLY)
            )));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", TEST_TRASH_TYPE.name())
                            .header("Authorization", "Bearer " + token)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos.length()").value(2));
        }

        @Test
        @DisplayName("ADMIN — RAID_ONLY 항목 포함 후 200을 반환한다")
        void userPrincipal_admin_includesRaidOnly() throws Exception {
            final UUID adminId = UUID.randomUUID();
            final String token = jwtTokenIssuer.issueAccess(adminId, "ADMIN", "ACTIVE", null);

            given(raidRecordQueryService.findOfficialTrashPhotos(
                    eq(raidId), eq(TEST_TRASH_TYPE), isNull(), eq(20), eq(adminId), eq("ADMIN")
            )).willReturn(buildTrashPhotosResponse(raidId, List.of(
                    buildPhotoItem("photo-public-01", PUBLIC),
                    buildPhotoItem("photo-raid-01", RAID_ONLY)
            )));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", TEST_TRASH_TYPE.name())
                            .header("Authorization", "Bearer " + token)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos.length()").value(2));
        }

        @Test
        @DisplayName("SUPER_ADMIN — RAID_ONLY 항목 포함 후 200을 반환한다")
        void userPrincipal_superAdmin_includesRaidOnly() throws Exception {
            final UUID superAdminId = UUID.randomUUID();
            final String token = jwtTokenIssuer.issueAccess(superAdminId, "SUPER_ADMIN", "ACTIVE", null);

            given(raidRecordQueryService.findOfficialTrashPhotos(
                    eq(raidId), eq(TEST_TRASH_TYPE), isNull(), eq(20), eq(superAdminId), eq("SUPER_ADMIN")
            )).willReturn(buildTrashPhotosResponse(raidId, List.of(
                    buildPhotoItem("photo-public-01", PUBLIC),
                    buildPhotoItem("photo-raid-01", RAID_ONLY)
            )));

            mockMvc.perform(get("/api/v1/raid-records/official/{raidId}/trash-photos", raidId)
                            .param("trashType", TEST_TRASH_TYPE.name())
                            .header("Authorization", "Bearer " + token)
                            .accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photos.length()").value(2));
        }
    }

    // ──────────────────────────────────────────────────────────────
    // 픽스처 헬퍼
    // ──────────────────────────────────────────────────────────────

    private static OfficialRecordDetailResponse buildOfficialDetailResponse(final UUID raidId) {
        return new OfficialRecordDetailResponse(
                raidId,
                RaidType.OFFICIAL,
                RaidStatus.COMPLETED,
                "security-test-official-raid",
                null,
                null,
                Instant.now().minusSeconds(7200),
                Instant.now().minusSeconds(3600),
                Instant.now().minusSeconds(1800),
                new OfficialRecordDetailResponse.Summary(
                        5L,
                        10L,
                        new OfficialRecordDetailResponse.UncollectedMetric(
                                OfficialRecordDetailResponse.UncollectedStatus.NOT_AVAILABLE, null)
                ),
                new OfficialRecordDetailResponse.Heatmap(List.of()),
                List.of()
        );
    }

    private static RecordTrashPhotoCursorResponse buildTrashPhotosResponse(
            final UUID raidId,
            final List<RecordTrashPhotoCursorResponse.TrashPhotoItem> photos) {
        return new RecordTrashPhotoCursorResponse(raidId, TEST_TRASH_TYPE, photos, null, false);
    }

    private static RecordTrashPhotoCursorResponse.TrashPhotoItem buildPhotoItem(
            final String photoId, final String visibility) {
        return new RecordTrashPhotoCursorResponse.TrashPhotoItem(
                photoId,
                "s3/key/" + photoId,
                "image/jpeg",
                visibility,
                Instant.now()
        );
    }

    private static UserResponse buildGuestUserResponse(final UUID userId, final UUID guestId) {
        return new UserResponse(
                userId,
                "GUEST",
                null,
                guestId,
                null,
                null,
                null,
                null,
                null,
                Instant.now(),
                OffsetDateTime.now(ZoneOffset.UTC)
        );
    }
}
