package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.GuestAuthentication;
import kr.echoturtle.monolithicapp.common.security.GuestPrincipal;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.HomeService;
import kr.echoturtle.monolithicapp.engagement.application.RaidAuthorization;
import kr.echoturtle.monolithicapp.engagement.application.RaidLifecycleService;
import kr.echoturtle.monolithicapp.engagement.domain.RaidStatus;
import kr.echoturtle.monolithicapp.engagement.domain.RaidType;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionMetaResponse;
import kr.echoturtle.monolithicapp.engagement.dto.HostQrSessionResponse;
import kr.echoturtle.monolithicapp.engagement.dto.RaidResponse;
import kr.echoturtle.monolithicapp.engagement.error.EngagementErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.RequestMethod;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willDoNothing;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link RaidController} Web 레이어 Slice 테스트.
 *
 * <p>GuestSessionFilter·JwtAuthFilter를 excludeFilters로 제외하고
 * {@link RaidActorResolver}·{@link RaidAuthorization}을 실제 빈으로 포함하여
 * {@code @PreAuthorize} SpEL 평가를 검증한다.
 * service 레이어 의존은 {@link MockitoBean}으로 제공하여 Web 레이어만 격리한다.</p>
 *
 * <p>미인증(anonymous) 요청은 SecurityConfig 의 {@code anyRequest().authenticated()} 에 의해
 * AuthenticationEntryPoint(CommonAuthenticationEntryPoint) → 401 로 차단된다.</p>
 *
 * @since 2026-04-30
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
class RaidControllerSliceTest {

    private static final UUID RAID_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID CREATOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000010");
    private static final UUID OTHER_USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000020");
    private static final UUID MANAGER_ID = UUID.fromString("00000000-0000-0000-0000-000000000030");

    private static final String MINIMAL_UPDATE_BODY = "{}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RaidLifecycleService raidLifecycleService;

    @MockitoBean
    private HomeService homeService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    // -----------------------------------------------------------------------
    // 인증 헬퍼
    // -----------------------------------------------------------------------

    /** ROLE_USER 만 부여된 일반 인증 user. */
    private static RequestPostProcessor userAuth(final UUID userId) {
        final UserPrincipal principal = new UserPrincipal(userId, "USER", "ACTIVE", null);
        return authentication(new UserAuthentication(principal));
    }

    /** ROLE_USER + 추가 role 부여 인증 user. */
    private static RequestPostProcessor userAuthWithRole(final UUID userId, final String role) {
        final UserPrincipal principal = new UserPrincipal(userId, "USER", "ACTIVE", null);
        return authentication(new UsernamePasswordAuthenticationToken(
                principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority(role))
        ));
    }

    /** GuestPrincipal — isAuthenticatedNonGuest 차단 대상. */
    private static RequestPostProcessor guestAuth() {
        final GuestPrincipal guestPrincipal = new GuestPrincipal(UUID.randomUUID(), UUID.randomUUID());
        return authentication(new GuestAuthentication(guestPrincipal));
    }

    // -----------------------------------------------------------------------
    // service stub 헬퍼 — service가 mock이므로 200/204 케이스에 stub 필요
    // -----------------------------------------------------------------------

    private void stubServiceSuccess(final EndpointSpec spec) {
        switch (spec.name()) {
            case "GET host-qr" ->
                    given(raidLifecycleService.getHostQrSession(eq(RAID_ID), any()))
                            .willReturn(new HostQrSessionMetaResponse(
                                    RAID_ID, "ACTIVE",
                                    OffsetDateTime.now(),
                                    OffsetDateTime.now().plusMinutes(30)));
            case "POST activation" ->
                    given(raidLifecycleService.activateRaid(eq(RAID_ID), any()))
                            .willReturn(new HostQrSessionResponse(
                                    RAID_ID, "ACTIVE", "token",
                                    OffsetDateTime.now(),
                                    OffsetDateTime.now().plusMinutes(30)));
            case "POST host-qr/reissue" ->
                    given(raidLifecycleService.reissueActiveQrToken(eq(RAID_ID), any()))
                            .willReturn(new HostQrSessionResponse(
                                    RAID_ID, "ACTIVE", "reissued-token",
                                    OffsetDateTime.now(),
                                    OffsetDateTime.now().plusMinutes(30)));
            case "POST cancel" ->
                    willDoNothing().given(raidLifecycleService).cancelRaid(eq(RAID_ID), any());
            case "POST completion" ->
                    willDoNothing().given(raidLifecycleService).completeRaid(eq(RAID_ID), any());
            case "PATCH update" ->
                    given(raidLifecycleService.updateCitizenRaid(eq(RAID_ID), any(), any()))
                            .willReturn(new RaidResponse(
                                    RAID_ID, RaidType.CITIZEN, RaidStatus.SCHEDULED,
                                    "title", "desc", "loc", 37.0, 127.0, 10, 0,
                                    null, null, null, null, CREATOR_ID, "creator", false));
            default -> throw new IllegalArgumentException("Unknown endpoint: " + spec.name());
        }
    }

    /** service가 FORBIDDEN(ENG_003)을 throw하도록 설정. */
    private void stubServiceForbidden(final EndpointSpec spec) {
        final BusinessException forbidden = new BusinessException(EngagementErrorCode.FORBIDDEN);
        switch (spec.name()) {
            case "GET host-qr" ->
                    given(raidLifecycleService.getHostQrSession(eq(RAID_ID), any())).willThrow(forbidden);
            case "POST activation" ->
                    given(raidLifecycleService.activateRaid(eq(RAID_ID), any())).willThrow(forbidden);
            case "POST host-qr/reissue" ->
                    given(raidLifecycleService.reissueActiveQrToken(eq(RAID_ID), any())).willThrow(forbidden);
            case "POST cancel" ->
                    willThrow(forbidden).given(raidLifecycleService).cancelRaid(eq(RAID_ID), any());
            case "POST completion" ->
                    willThrow(forbidden).given(raidLifecycleService).completeRaid(eq(RAID_ID), any());
            case "PATCH update" ->
                    given(raidLifecycleService.updateCitizenRaid(eq(RAID_ID), any(), any())).willThrow(forbidden);
            default -> throw new IllegalArgumentException("Unknown endpoint: " + spec.name());
        }
    }

    /** service가 RAID_NOT_FOUND(ENG_001)을 throw하도록 설정. */
    private void stubServiceNotFound(final EndpointSpec spec) {
        final BusinessException notFound = new BusinessException(EngagementErrorCode.RAID_NOT_FOUND);
        switch (spec.name()) {
            case "GET host-qr" ->
                    given(raidLifecycleService.getHostQrSession(eq(RAID_ID), any())).willThrow(notFound);
            case "POST activation" ->
                    given(raidLifecycleService.activateRaid(eq(RAID_ID), any())).willThrow(notFound);
            case "POST host-qr/reissue" ->
                    given(raidLifecycleService.reissueActiveQrToken(eq(RAID_ID), any())).willThrow(notFound);
            case "POST cancel" ->
                    willThrow(notFound).given(raidLifecycleService).cancelRaid(eq(RAID_ID), any());
            case "POST completion" ->
                    willThrow(notFound).given(raidLifecycleService).completeRaid(eq(RAID_ID), any());
            case "PATCH update" ->
                    given(raidLifecycleService.updateCitizenRaid(eq(RAID_ID), any(), any())).willThrow(notFound);
            default -> throw new IllegalArgumentException("Unknown endpoint: " + spec.name());
        }
    }

    // -----------------------------------------------------------------------
    // 테스트 매트릭스용 endpoint 명세
    // -----------------------------------------------------------------------

    /**
     * 호스트 관리 6 endpoint 명세 스트림 — 5 기존 + PATCH update.
     */
    static Stream<EndpointSpec> hostManageEndpoints() {
        return Stream.of(
                new EndpointSpec("GET host-qr", RequestMethod.GET,
                        "/api/v1/raids/{raidId}/host-qr", 200, 403),
                new EndpointSpec("POST activation", RequestMethod.POST,
                        "/api/v1/raids/{raidId}/activation", 200, 403),
                new EndpointSpec("POST host-qr/reissue", RequestMethod.POST,
                        "/api/v1/raids/{raidId}/host-qr/reissue", 200, 403),
                new EndpointSpec("POST cancel", RequestMethod.POST,
                        "/api/v1/raids/{raidId}/cancellation-requests", 204, 403),
                new EndpointSpec("POST completion", RequestMethod.POST,
                        "/api/v1/raids/{raidId}/completion", 204, 403),
                new EndpointSpec("PATCH update", RequestMethod.PATCH,
                        "/api/v1/raids/{raidId}", 200, 403)
        );
    }

    // -----------------------------------------------------------------------
    // 슬라이스 컨텍스트 로딩 기본 검증
    // -----------------------------------------------------------------------

    @org.junit.jupiter.api.Test
    @DisplayName("Slice context 로딩 검증")
    void sliceLoads() {
        // context load success
    }

    // -----------------------------------------------------------------------
    // 인증/Guest 차단 — @PreAuthorize SpEL 검증 (6 endpoint 일괄)
    // -----------------------------------------------------------------------

    /**
     * 미인증/Guest principal 차단 시나리오 — isAuthenticatedNonGuest(authentication) SpEL.
     *
     * <p>미인증(anonymous): SecurityConfig 의 {@code anyRequest().authenticated()} 에 의해
     * AuthenticationEntryPoint → 401 반환.
     * Guest principal: SpEL {@code @raidActorResolver.isAuthenticatedNonGuest} → false → 403 반환.</p>
     */
    @Nested
    @DisplayName("인증/Guest 차단 — @PreAuthorize SpEL")
    class AuthenticationBoundary {

        @ParameterizedTest(name = "{0} — Guest principal → 403")
        @MethodSource("kr.echoturtle.monolithicapp.engagement.api.RaidControllerSliceTest#hostManageEndpoints")
        void guest_principal_blocked(final EndpointSpec spec) throws Exception {
            // isAuthenticatedNonGuest: principal instanceof UserPrincipal → false → 403
            mockMvc.perform(spec.request(RAID_ID).with(guestAuth()).with(csrf()))
                    .andExpect(status().isForbidden());
        }

        @ParameterizedTest(name = "{0} — 미인증(anonymous) → 401")
        @MethodSource("kr.echoturtle.monolithicapp.engagement.api.RaidControllerSliceTest#hostManageEndpoints")
        void anonymous_request_blocked_with_401(final EndpointSpec spec) throws Exception {
            // SecurityConfig anyRequest().authenticated() → AnonymousAuthenticationToken 미통과 → 401
            mockMvc.perform(spec.request(RAID_ID).with(anonymous()).with(csrf()))
                    .andExpect(status().isUnauthorized());
        }
    }

    // -----------------------------------------------------------------------
    // 정책 매트릭스 — creator 허용
    // -----------------------------------------------------------------------

    /**
     * creator 허용 시나리오.
     */
    @Nested
    @DisplayName("정책 매트릭스 — creator 허용 (CITIZEN / OFFICIAL 공통)")
    class CreatorAllowed {

        @BeforeEach
        void setUp() {
            // creator ID 로 인증 user — service는 성공 응답 반환
        }

        @ParameterizedTest(name = "{0} — creator → {1} 응답")
        @MethodSource("kr.echoturtle.monolithicapp.engagement.api.RaidControllerSliceTest#hostManageEndpoints")
        void creator_gets_success(final EndpointSpec spec) throws Exception {
            stubServiceSuccess(spec);

            mockMvc.perform(spec.request(RAID_ID).with(userAuth(CREATOR_ID)).with(csrf()))
                    .andExpect(status().is(spec.expectedSuccessStatus()));
        }
    }

    // -----------------------------------------------------------------------
    // 정책 매트릭스 — CITIZEN raid 비-creator 거부
    // -----------------------------------------------------------------------

    /**
     * CITIZEN raid: creator 이외 모든 actor 거부 — service가 FORBIDDEN throw.
     */
    @Nested
    @DisplayName("정책 매트릭스 — CITIZEN raid (creator 외 거부)")
    class CitizenRaidPolicy {

        @ParameterizedTest(name = "{0} — 비-creator 일반 user → 403 (ENG_003)")
        @MethodSource("kr.echoturtle.monolithicapp.engagement.api.RaidControllerSliceTest#hostManageEndpoints")
        void non_creator_user_denied(final EndpointSpec spec) throws Exception {
            stubServiceForbidden(spec);

            mockMvc.perform(spec.request(RAID_ID).with(userAuth(OTHER_USER_ID)).with(csrf()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ENG_003"));
        }

        @ParameterizedTest(name = "{0} — RAID_MANAGER 도 CITIZEN 은 403 (ENG_003)")
        @MethodSource("kr.echoturtle.monolithicapp.engagement.api.RaidControllerSliceTest#hostManageEndpoints")
        void manager_denied_for_citizen_raid(final EndpointSpec spec) throws Exception {
            // CITIZEN raid에서 RAID_MANAGER는 service 레벨에서 FORBIDDEN
            stubServiceForbidden(spec);

            mockMvc.perform(spec.request(RAID_ID)
                            .with(userAuthWithRole(MANAGER_ID, "ROLE_RAID_MANAGER"))
                            .with(csrf()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ENG_003"));
        }
    }

    // -----------------------------------------------------------------------
    // 정책 매트릭스 — OFFICIAL raid RAID_MANAGER 허용 (M-11 정합)
    // -----------------------------------------------------------------------

    /**
     * OFFICIAL raid: RAID_MANAGER 허용 시나리오 — M-11 정합.
     */
    @Nested
    @DisplayName("정책 매트릭스 — OFFICIAL raid RAID_MANAGER 허용 (M-11 회복)")
    class OfficialRaidManagerPolicy {

        @ParameterizedTest(name = "{0} — RAID_MANAGER + OFFICIAL → {1} 응답")
        @MethodSource("kr.echoturtle.monolithicapp.engagement.api.RaidControllerSliceTest#hostManageEndpoints")
        void manager_allowed_for_official_raid(final EndpointSpec spec) throws Exception {
            stubServiceSuccess(spec);

            mockMvc.perform(spec.request(RAID_ID)
                            .with(userAuthWithRole(MANAGER_ID, "ROLE_RAID_MANAGER"))
                            .with(csrf()))
                    .andExpect(status().is(spec.expectedSuccessStatus()));
        }

        @ParameterizedTest(name = "{0} — ROLE_ADMIN + OFFICIAL → {1} 응답")
        @MethodSource("kr.echoturtle.monolithicapp.engagement.api.RaidControllerSliceTest#hostManageEndpoints")
        void admin_allowed_for_official_raid(final EndpointSpec spec) throws Exception {
            stubServiceSuccess(spec);

            mockMvc.perform(spec.request(RAID_ID)
                            .with(userAuthWithRole(MANAGER_ID, "ROLE_ADMIN"))
                            .with(csrf()))
                    .andExpect(status().is(spec.expectedSuccessStatus()));
        }

        @ParameterizedTest(name = "{0} — 일반 user + OFFICIAL → 403 (ENG_003)")
        @MethodSource("kr.echoturtle.monolithicapp.engagement.api.RaidControllerSliceTest#hostManageEndpoints")
        void non_manager_user_denied_for_official_raid(final EndpointSpec spec) throws Exception {
            stubServiceForbidden(spec);

            mockMvc.perform(spec.request(RAID_ID).with(userAuth(OTHER_USER_ID)).with(csrf()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ENG_003"));
        }
    }

    // -----------------------------------------------------------------------
    // 404 vs 403 분리 — M-2 ③ 회귀 방지
    // -----------------------------------------------------------------------

    /**
     * 인증 OK + raid 미존재 → 404 (403 아님).
     *
     * <p>{@link RaidAuthorization}이 DB 조회를 하지 않으므로 미존재 raid 에 대해
     * 인가 fail(403) 이 아닌 리소스 미존재(404) 가 정확하게 반환됨을 보장한다.</p>
     */
    @Nested
    @DisplayName("404 vs 403 분리 — raid 미존재 시 404 (M-2 ③)")
    class NotFoundVsForbidden {

        @ParameterizedTest(name = "{0} — raid 미존재 + 인증 user → 404 (ENG_001, 403 아님)")
        @MethodSource("kr.echoturtle.monolithicapp.engagement.api.RaidControllerSliceTest#hostManageEndpoints")
        void missing_raid_returns_404_not_403(final EndpointSpec spec) throws Exception {
            stubServiceNotFound(spec);

            mockMvc.perform(spec.request(RAID_ID).with(userAuth(OTHER_USER_ID)).with(csrf()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ENG_001"));
        }
    }

    // -----------------------------------------------------------------------
    // 테스트 매트릭스용 endpoint 명세 record
    // -----------------------------------------------------------------------

    /**
     * 호스트 관리 endpoint 명세 — 요청 생성 + 기대 응답 코드를 캡슐화한다.
     *
     * @param name                  endpoint 식별명
     * @param method                HTTP 메서드
     * @param pathTemplate          URL 템플릿 ({raidId} 포함)
     * @param expectedSuccessStatus 정상 처리 HTTP status
     * @param expectedDeniedStatus  거부 처리 HTTP status
     */
    record EndpointSpec(
            String name,
            RequestMethod method,
            String pathTemplate,
            int expectedSuccessStatus,
            int expectedDeniedStatus
    ) {

        /**
         * raidId 를 바인딩한 MockMvc 요청 빌더를 반환한다.
         *
         * @param raidId 대상 레이드 ID
         * @return MockHttpServletRequestBuilder
         */
        MockHttpServletRequestBuilder request(final UUID raidId) {
            return switch (this.method) {
                case GET -> get(this.pathTemplate, raidId);
                case POST -> post(this.pathTemplate, raidId).contentType(MediaType.APPLICATION_JSON);
                case PATCH -> patch(this.pathTemplate, raidId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MINIMAL_UPDATE_BODY);
                default -> throw new IllegalStateException("지원하지 않는 메서드: " + this.method);
            };
        }

        @Override
        public String toString() {
            return this.name;
        }
    }
}
