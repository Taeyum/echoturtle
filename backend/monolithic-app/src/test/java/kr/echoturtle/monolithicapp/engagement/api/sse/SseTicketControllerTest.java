package kr.echoturtle.monolithicapp.engagement.api.sse;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.api.GlobalExceptionHandler;
import kr.echoturtle.monolithicapp.common.api.ProblemDetailFactory;
import kr.echoturtle.monolithicapp.common.config.ClockConfig;
import kr.echoturtle.monolithicapp.common.security.ExpireRefreshCookieProvider;
import kr.echoturtle.monolithicapp.common.security.GuestAuthentication;
import kr.echoturtle.monolithicapp.common.security.GuestPrincipal;
import kr.echoturtle.monolithicapp.common.security.UserAuthentication;
import kr.echoturtle.monolithicapp.common.security.UserPrincipal;
import kr.echoturtle.monolithicapp.engagement.api.RaidActorResolver;
import kr.echoturtle.monolithicapp.engagement.application.port.in.IssueSseTicketUseCase;
import kr.echoturtle.monolithicapp.engagement.dto.SseTicketResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link SseTicketController} Web 레이어 슬라이스 테스트.
 *
 * <p>GuestSessionFilter·JwtAuthFilter를 excludeFilters로 제외하고
 * {@link RaidActorResolver}를 실제 빈으로 포함하여 {@code @PreAuthorize} SpEL 평가를 검증한다.
 * {@link IssueSseTicketUseCase}는 {@link MockitoBean}으로 대체하여 Web 레이어만 격리한다.</p>
 *
 * @since 2026-05
 */
@WebMvcTest(
        controllers = SseTicketController.class,
        excludeFilters = {
                @ComponentScan.Filter(
                        type = FilterType.ASSIGNABLE_TYPE,
                        classes = {GuestSessionFilter.class, JwtAuthFilter.class, FetchMetadataCsrfFilter.class}
                )
        }
)
@Import({
        GlobalExceptionHandler.class,
        ProblemDetailFactory.class,
        ClockConfig.class,
        RaidActorResolver.class,
        SseTicketControllerTest.MethodSecurityTestConfig.class
})
class SseTicketControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private IssueSseTicketUseCase ticketService;

    @MockitoBean
    private ExpireRefreshCookieProvider expireRefreshCookieProvider;

    /**
     * {@code @EnableMethodSecurity}를 활성화하고 CSRF를 비활성화하는 테스트 전용 Security 설정.
     *
     * <p>기본 {@code @WebMvcTest} SecurityAutoConfiguration은 {@link EnableMethodSecurity}를
     * 적용하지 않으므로 {@link TestConfiguration}으로 명시 활성화한다.</p>
     *
     * @since 2026-05
     */
    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {

        /**
         * CSRF 비활성화 + anyRequest().authenticated() + 미인증 시 401 반환을 적용한 테스트 전용 SecurityFilterChain을 생성한다.
         *
         * @param http HttpSecurity 빌더
         * @return SecurityFilterChain
         * @throws Exception 설정 중 예외
         */
        @Bean
        SecurityFilterChain testSecurityFilterChain(final HttpSecurity http) throws Exception {
            final AuthenticationEntryPoint entryPoint = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
            http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint))
                    .authorizeHttpRequests(registry -> registry.anyRequest().authenticated());
            return http.build();
        }
    }

    // =========================================================================
    // Happy Path (40%)
    // =========================================================================

    @Nested
    @DisplayName("Happy Path — 정상 발급")
    class HappyPath {

        @Test
        @DisplayName("인증된 사용자 요청은 201과 ticket, raidId, ttlSeconds, expiresAt을 반환한다")
        void issueCreated() throws Exception {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final Instant expiresAt = Instant.now().plus(Duration.ofSeconds(10));
            final SseTicketResponse response = new SseTicketResponse("ticket-abc", raidId, expiresAt, 10L);
            final UserPrincipal principal = new UserPrincipal(userId, "USER", "ACTIVE", null);

            when(ticketService.issue(any(), any())).thenReturn(response);

            mockMvc.perform(post("/api/v1/sse/tickets")
                            .with(authentication(new UserAuthentication(principal)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("raidId", raidId))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.ticket").value("ticket-abc"))
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.ttlSeconds").value(10))
                    .andExpect(jsonPath("$.expiresAt").isString())
                    .andExpect(result -> {
                        final String body = result.getResponse().getContentAsString();
                        final String value = com.jayway.jsonpath.JsonPath.read(body, "$.expiresAt");
                        Instant.parse(value);
                    });
        }

        @Test
        @DisplayName("ADMIN 역할 사용자도 201로 ticket을 발급할 수 있다")
        void issueCreatedForAdminUser() throws Exception {
            final UUID userId = UUID.randomUUID();
            final UUID raidId = UUID.randomUUID();
            final SseTicketResponse response = new SseTicketResponse("admin-ticket", raidId,
                    Instant.now().plus(Duration.ofSeconds(10)), 10L);
            final UserPrincipal principal = new UserPrincipal(userId, "ADMIN", "ACTIVE", null);

            when(ticketService.issue(any(), any())).thenReturn(response);

            mockMvc.perform(post("/api/v1/sse/tickets")
                            .with(authentication(new UserAuthentication(principal)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("raidId", raidId))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.ticket").value("admin-ticket"))
                    .andExpect(jsonPath("$.raidId").value(raidId.toString()))
                    .andExpect(jsonPath("$.ttlSeconds").value(10));
        }
    }

    // =========================================================================
    // Edge Case (30%)
    // =========================================================================

    @Nested
    @DisplayName("Edge Case — 경계 조건")
    class EdgeCase {

        @Test
        @DisplayName("raidId가 null이면 400을 반환한다")
        void missingRaidIdReturns400() throws Exception {
            final UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "USER", "ACTIVE", null);

            mockMvc.perform(post("/api/v1/sse/tickets")
                            .with(authentication(new UserAuthentication(principal)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("Guest principal은 @PreAuthorize에서 403으로 차단된다")
        void guestPrincipalIsBlocked() throws Exception {
            final GuestPrincipal guestPrincipal = new GuestPrincipal(UUID.randomUUID(), UUID.randomUUID());
            // GuestAuthentication은 isAuthenticated=true이나 UserPrincipal이 아니므로
            // @PreAuthorize("@raidActorResolver.isAuthenticatedNonGuest(...)") → false → 403
            mockMvc.perform(post("/api/v1/sse/tickets")
                            .with(authentication(new GuestAuthentication(guestPrincipal)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("raidId", UUID.randomUUID()))))
                    .andExpect(status().isForbidden());
        }
    }

    // =========================================================================
    // Negative Test (30%)
    // =========================================================================

    @Nested
    @DisplayName("Negative Test — 인증 실패")
    class NegativeTest {

        @Test
        @DisplayName("미인증 요청은 anyRequest().authenticated() 규칙에 의해 401로 차단된다")
        void unauthenticated() throws Exception {
            // CSRF 비활성화된 TestConfig + SecurityConfig anyRequest().authenticated() → 401
            mockMvc.perform(post("/api/v1/sse/tickets")
                            .with(anonymous())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("raidId", UUID.randomUUID()))))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("Content-Type 미포함 요청은 415 Unsupported Media Type으로 차단된다")
        void missingContentTypeReturns415() throws Exception {
            // GlobalExceptionHandler가 HttpMediaTypeNotSupportedException을 처리하여 415 반환
            final UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "USER", "ACTIVE", null);

            mockMvc.perform(post("/api/v1/sse/tickets")
                            .with(authentication(new UserAuthentication(principal)))
                            .content(objectMapper.writeValueAsString(Map.of("raidId", UUID.randomUUID()))))
                    .andExpect(status().isUnsupportedMediaType());
        }

        @Test
        @DisplayName("요청 바디가 비어 있으면 400을 반환한다")
        void emptyBodyReturns400() throws Exception {
            final UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "USER", "ACTIVE", null);

            mockMvc.perform(post("/api/v1/sse/tickets")
                            .with(authentication(new UserAuthentication(principal)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(""))
                    .andExpect(status().isBadRequest());
        }
    }
}
