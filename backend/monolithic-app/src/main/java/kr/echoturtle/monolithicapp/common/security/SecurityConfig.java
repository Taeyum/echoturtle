package kr.echoturtle.monolithicapp.common.security;

import kr.echoturtle.monolithicapp.auth.infrastructure.security.FetchMetadataCsrfFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.GuestSessionFilter;
import kr.echoturtle.monolithicapp.auth.infrastructure.security.JwtAuthFilter;
import kr.echoturtle.monolithicapp.common.web.CorrelationIdFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.RegexRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * 모놀리스 데모 앱의 Security 골격.
 *
 * <p>설계 근거: docs/03_security.md §5</p>
 *
 * <ul>
 *   <li>STATELESS — JSESSION 미사용. JWT 기반 인증.</li>
 *   <li>{@link TrustedHeaderStrippingFilter} → 외부 위조 신뢰 헤더 4종 제거 (최우선).</li>
 *   <li>{@link FetchMetadataCsrfFilter} → Fetch Metadata 기반 CSRF 방어 (인증 필터 앞에 위치).</li>
 *   <li>{@link GuestSessionFilter} → 쿠키 GUEST_SESSION 해석 후 SecurityContext 주입.</li>
 *   <li>{@link JwtAuthFilter} → Authorization Bearer 헤더 해석 후 SecurityContext 주입.</li>
 *   <li>공개 엔드포인트는 명시적으로 permitAll, 그 외는 authenticated.</li>
 *   <li>{@code @EnableMethodSecurity} → 메서드 레벨 {@code @PreAuthorize("hasRole('SUPER_ADMIN')")}
 *       형태 권한 표현식을 활성화한다. {@link UserAuthentication} 이 {@code ROLE_{role}} 접두사를
 *       자동 부여하므로 {@code hasRole(...)} 표현식은 접두사 없는 role 명만 사용한다.</li>
 * </ul>
 *
 * @since 2026-04-22
 */
@Configuration
@EnableConfigurationProperties({CorsProperties.class, CsrfOriginAllowlistProperties.class})
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String UUID_PATTERN =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

    private final JwtAuthFilter jwtAuthFilter;
    private final GuestSessionFilter guestSessionFilter;
    private final TrustedHeaderStrippingFilter trustedHeaderStrippingFilter;
    private final FetchMetadataCsrfFilter fetchMetadataCsrfFilter;
    private final AuthenticationEntryPoint commonAuthenticationEntryPoint;
    private final AccessDeniedHandler commonAccessDeniedHandler;
    private final CorsProperties corsProperties;

    /**
     * Spring Security 6.x SecurityFilterChain.
     *
     * @param http HttpSecurity 빌더
     * @return SecurityFilterChain
     * @throws Exception 빌더 예외
     */
    @Bean
    public SecurityFilterChain filterChain(final HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(this.corsConfigurationSource()))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .exceptionHandling(eh -> eh
                        .authenticationEntryPoint(this.commonAuthenticationEntryPoint)
                        .accessDeniedHandler(this.commonAccessDeniedHandler))
                .authorizeHttpRequests(reg -> reg
                        // 공개 시스템
                        .requestMatchers(
                                "/.well-known/jwks.json",
                                "/actuator/health",
                                "/actuator/info"
                        ).permitAll()
                        // 인증/인가 공개 엔드포인트
                        .requestMatchers(
                                "/api/v1/auth/oauth/**",
                                "/api/v1/auth/token/refresh"
                        ).permitAll()
                        // WebSocket 핸드셰이크 — SockJS HTTP 요청 허용 (STOMP 인증은 CONNECT 프레임에서 수행)
                        .requestMatchers("/ws/chat/**").permitAll()
                        .requestMatchers(new RegexRequestMatcher(
                                "^/api/v1/raids/" + UUID_PATTERN + "$",
                                HttpMethod.GET.name()
                        )).permitAll()
                        // SSE 스트림 — EventSource는 Authorization 헤더 미지원, ticket 기반 인증
                        .requestMatchers(new RegexRequestMatcher(
                                "^/api/v1/raids/" + UUID_PATTERN + "/trash-stream(?:\\?.*)?$",
                                HttpMethod.GET.name()
                        )).permitAll()
                        // 공개 GET — 조회 전용
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/raids/official",
                                "/api/v1/raids/citizen",
                                "/api/v1/raids/citizen/location-stats",
                                "/api/v1/raids/citizen/explore",
                                "/api/v1/raids/{raidId}/trash-stats/live",
                                "/api/v1/raids/{raidId}/trash-photos/live",
                                "/api/v1/raids/home/active",
                                "/api/v1/raids/home/idle",
                                "/api/v1/home/active",
                                "/api/v2/home/active",
                                "/api/v1/raid-records/official",
                                "/api/v1/raid-records/citizen",
                                "/api/v1/raid-records/citizen/{raidId}",
                                "/api/v1/raid-records/official/{raidId}",
                                "/api/v1/raid-records/official/{raidId}/trash-photos",
                                "/api/v1/rankings/cumulative",
                                "/api/v1/badges",
                                "/api/v1/chat/raids/{raidId}/messages",
                                "/api/v1/chat/raids/{raidId}/photos",
                                "/api/v1/chat/raids/{raidId}/photos/{photoId}/binary",
                                "/api/v1/participations/{participationId}/share-card",
                                "/api/v1/share/map-image",
                                "/api/v1/robot-devices/active-positions",
                                "/api/v1/robot-collections/today-stats",
                                "/api/v1/heatmaps/{raidId}",
                                "/api/v1/raids/{raidId}/trash-summary"
                        ).permitAll()
                        // 그 외는 인증 필요 (USER 또는 GUEST principal)
                        .anyRequest().authenticated())
                .addFilterBefore(this.trustedHeaderStrippingFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(this.fetchMetadataCsrfFilter, TrustedHeaderStrippingFilter.class)
                .addFilterAfter(this.guestSessionFilter, FetchMetadataCsrfFilter.class)
                .addFilterAfter(this.jwtAuthFilter, GuestSessionFilter.class);
        return http.build();
    }

    /**
     * CorrelationIdFilter를 서블릿 컨테이너 레벨에 최우선으로 등록한다.
     *
     * <p>SecurityFilterChain보다 앞에 위치하여 인증 단계에서도 traceId를 사용할 수 있도록 한다.</p>
     *
     * @param filter CorrelationIdFilter 빈
     * @return FilterRegistrationBean
     */
    @Bean
    public FilterRegistrationBean<CorrelationIdFilter> correlationIdFilterRegistration(
            final CorrelationIdFilter filter) {
        final FilterRegistrationBean<CorrelationIdFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns("/*");
        return registration;
    }

    /**
     * CORS 설정. dev/prod profile별 origin은 application-{profile}.yml 의 cors.allowed-origins로 주입.
     *
     * @return CorsConfigurationSource
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        final CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(this.corsProperties.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With", "X-Request-Id"));
        config.setExposedHeaders(List.of("X-Request-Id"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        final UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
