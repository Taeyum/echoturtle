package kr.echoturtle.monolithicapp.engagement.api;

import kr.echoturtle.monolithicapp.auth.application.GuestSessionService;
import kr.echoturtle.monolithicapp.auth.infrastructure.jwt.JwtTokenValidator;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.GuestAuthentication;
import kr.echoturtle.monolithicapp.common.security.GuestPrincipal;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.application.ParticipationService;
import kr.echoturtle.monolithicapp.engagement.domain.ActorState;
import kr.echoturtle.monolithicapp.engagement.domain.ParticipationStatus;
import kr.echoturtle.monolithicapp.engagement.dto.ParticipationResponse;
import kr.echoturtle.monolithicapp.user.application.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link RaidParticipationController} Web 레이어 Slice 테스트.
 *
 * <p>GuestSessionFilter와 JwtAuthFilter를 {@code excludeFilters}로 제외하고
 * 필터 의존성(GuestSessionService, JwtTokenValidator, UserService)을 {@link MockitoBean}으로 제공한다.
 * {@code authentication(...)} post-processor로 principal을 직접 주입하여
 * 컨트롤러의 principal 타입 분기 로직을 격리 검증한다.</p>
 *
 * @since 2026-04-25
 */
@WebMvcTest(
        controllers = RaidParticipationController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class})
class RaidParticipationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ParticipationService participationService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    // -----------------------------------------------------------------------
    // 공통 픽스처 헬퍼
    // -----------------------------------------------------------------------

    private static ParticipationResponse stubResponse(final UUID raidId, final UUID userId) {
        return new ParticipationResponse(
                UUID.randomUUID(),
                raidId,
                userId,
                new ParticipationResponse.UserSummary(userId, "GUEST", "USER", "테스트유저"),
                ActorState.GUEST,
                ParticipationStatus.APPLIED,
                OffsetDateTime.now(),
                null,
                null,
                null
        );
    }

    // -----------------------------------------------------------------------
    // Happy Path
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Happy Path")
    class HappyPath {

        @Test
        @DisplayName("UserPrincipal이 주입되면 apply가 호출되고 201 + Location 헤더를 반환한다")
        void apply_withUserPrincipal_returns201() throws Exception {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final UserPrincipal principal = new UserPrincipal(userId, "USER", "REGISTERED", null);
            final ParticipationResponse response = stubResponse(raidId, userId);

            given(participationService.apply(raidId, userId)).willReturn(response);

            // When + Then
            mockMvc.perform(post("/api/v1/raids/{raidId}/participations", raidId)
                            .with(authentication(new UserAuthentication(principal)))
                            .with(csrf()))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location",
                            "/api/v1/participations/" + response.id()));
        }

        @Test
        @DisplayName("GuestPrincipal이 주입되면 apply가 호출되고 201 + Location 헤더를 반환한다")
        void apply_withGuestPrincipal_returns201() throws Exception {
            // Given
            final UUID userId = UUID.randomUUID();
            final UUID guestId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final GuestPrincipal principal = new GuestPrincipal(userId, guestId);
            final ParticipationResponse response = stubResponse(raidId, userId);

            given(participationService.apply(raidId, userId)).willReturn(response);

            // When + Then
            mockMvc.perform(post("/api/v1/raids/{raidId}/participations", raidId)
                            .with(authentication(new GuestAuthentication(principal)))
                            .with(csrf()))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location",
                            "/api/v1/participations/" + response.id()));
        }
    }

    // -----------------------------------------------------------------------
    // Edge Case
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Edge Case")
    class EdgeCase {

        @Test
        @DisplayName("인증 없이 요청하면 SecurityFilterChain이 401을 반환한다")
        void apply_withoutAuthentication_returns401() throws Exception {
            // Given: authentication 없이 요청
            // Security 필터 체인이 anyRequest().authenticated() 규칙으로 컨트롤러 진입 전 401 처리
            final UUID raidId = UUID.randomUUID();

            // When + Then
            mockMvc.perform(post("/api/v1/raids/{raidId}/participations", raidId)
                            .with(csrf()))
                    .andExpect(status().isUnauthorized());

            // participationService.apply는 호출되지 않아야 한다
            then(participationService).should(never()).apply(any(), any());
        }
    }

    // -----------------------------------------------------------------------
    // Negative Test
    // -----------------------------------------------------------------------

    @Nested
    @DisplayName("Negative Test")
    class NegativeTest {

        @Test
        @DisplayName("알 수 없는 타입의 principal이 주입되면 AccessDeniedException으로 403을 반환한다")
        void apply_withUnknownPrincipalType_returns403() throws Exception {
            // Given: String은 AuthenticatedActor 구현체가 아니므로 default 분기에서 AccessDeniedException
            final UUID raidId = UUID.randomUUID();
            final UsernamePasswordAuthenticationToken unknownAuth =
                    new UsernamePasswordAuthenticationToken(
                            "unknown-string-principal",
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_USER"))
                    );

            // When + Then
            mockMvc.perform(post("/api/v1/raids/{raidId}/participations", raidId)
                            .with(authentication(unknownAuth))
                            .with(csrf()))
                    .andExpect(status().isForbidden());

            then(participationService).should(never()).apply(any(), any());
        }
    }
}
