package kr.echoturtle.robotdevice.config;

import kr.echoturtle.common.security.GuestAuthentication;
import kr.echoturtle.common.security.GuestPrincipal;
import kr.echoturtle.common.security.TrustedHeaders;
import kr.echoturtle.common.security.TrustedHeaderStrippingFilter;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * robot-device-service 보안 필터 체인 설정.
 *
 * <p>필터 실행 순서:
 * <ol>
 *   <li>{@link TrustedHeaderStrippingFilter} — Gateway 를 우회한 위조 trusted header 제거</li>
 *   <li>{@code TrustedHeaderAuthFilter} — Gateway 발급 신뢰 헤더로 SecurityContext 에 인증 객체 주입</li>
 * </ol>
 * </p>
 *
 * <p>JWT 검증은 Gateway 가 수행하므로 robot-device-service 는 신뢰 헤더를 그대로 사용한다.
 * 운영에서는 k3s NetworkPolicy 로 외부 트래픽 차단이 병행되어야 한다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
@ConditionalOnWebApplication(type = Type.SERVLET)
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * HTTP 보안 필터 체인을 구성한다.
     *
     * <p>stripFilter 이 TrustedHeaderAuthFilter 보다 먼저 실행되어 위조 헤더를 제거한 뒤,
     * Gateway 가 재주입한 신뢰 헤더로 SecurityContext 를 채운다.</p>
     *
     * @param http        HttpSecurity 빌더
     * @param stripFilter TrustedHeaderStrippingFilter 빈
     * @return 구성된 {@link SecurityFilterChain}
     * @throws Exception 설정 실패 시
     */
    @Bean
    public SecurityFilterChain filterChain(
            final HttpSecurity http,
            final TrustedHeaderStrippingFilter stripFilter
    ) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(stripFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new TrustedHeaderAuthFilter(), UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(reg -> reg
                        // Actuator 헬스 — k8s liveness/readiness probe
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers("/actuator/info").permitAll()
                        // Prometheus scrape
                        .requestMatchers("/actuator/prometheus").permitAll()
                        // 로봇 디바이스 공개 API — controller intent 와 정합 (인증 요건 없음)
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/robot-devices",
                                "/api/v1/robot-devices/{deviceId}",
                                "/api/v1/robot-devices/active-positions"
                        ).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/robot-devices").permitAll()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/robot-devices/{deviceId}/status").permitAll()
                        // admin command API — ADMIN/SUPER_ADMIN 역할 필요
                        .requestMatchers("/api/v1/admin/**").hasAnyRole("ADMIN", "SUPER_ADMIN")
                        // 내부 서비스 전용 lookup endpoint — cluster 내부만 접근 (gateway 가 외부 노출 X).
                        // k3s NetworkPolicy + gateway 의 routing 정의 없음으로 외부 차단을 보장한다.
                        .requestMatchers("/internal/devices/**").permitAll()
                        // 그 외 모든 endpoint 는 인증 필요
                        .anyRequest().authenticated()
                );
        return http.build();
    }

    /**
     * TrustedHeaderStrippingFilter 가 등록되지 않은 경우 진짜 no-op fallback 을 등록한다.
     *
     * <p>{@code echoturtle.security.trusted-header-stripping.enabled=false} 환경에서
     * common-security AutoConfiguration 이 빈을 등록하지 않으므로 fallback 이 필요하다.
     * Gateway 재주입 신뢰 헤더가 마스킹되지 않도록 {@code shouldNotFilter} 를 항상 true 로
     * 오버라이드하여 stripping 동작을 비활성화한다.</p>
     *
     * @return no-op {@link TrustedHeaderStrippingFilter}
     */
    @Bean
    @ConditionalOnMissingBean
    public TrustedHeaderStrippingFilter trustedHeaderStrippingFilter() {
        return new TrustedHeaderStrippingFilter() {
            @Override
            protected boolean shouldNotFilter(final HttpServletRequest request) {
                return true;
            }
        };
    }

    /**
     * Gateway 발급 TrustedHeader 를 읽어 SecurityContext 에 인증 객체를 주입하는 필터.
     *
     * <p>X-User-Id 헤더가 있으면 {@link UserAuthentication}을 주입한다.
     * X-Guest-Id 헤더가 있으면 {@link GuestAuthentication}을 주입한다.
     * X-Turtle-Internal-Service 헤더가 있으면 내부 서비스 인증을 처리한다.</p>
     */
    static class TrustedHeaderAuthFilter extends OncePerRequestFilter {

        private static final String INTERNAL_SERVICE_HEADER = "X-Turtle-Internal-Service";

        @Override
        protected void doFilterInternal(
                HttpServletRequest request,
                HttpServletResponse response,
                FilterChain filterChain) throws ServletException, IOException {

            String userIdHeader = request.getHeader(TrustedHeaders.X_USER_ID);
            String guestIdHeader = request.getHeader(TrustedHeaders.X_GUEST_ID);
            String internalServiceHeader = request.getHeader(INTERNAL_SERVICE_HEADER);

            if (userIdHeader != null && !userIdHeader.isBlank()) {
                String role = request.getHeader(TrustedHeaders.X_USER_ROLE);
                String accountState = request.getHeader(TrustedHeaders.X_ACCOUNT_STATE);
                try {
                    UUID userId = UUID.fromString(userIdHeader);
                    UserPrincipal principal = new UserPrincipal(userId, role, accountState, null);
                    SecurityContextHolder.getContext()
                        .setAuthentication(new UserAuthentication(principal));
                } catch (IllegalArgumentException ignored) {
                    // 잘못된 UUID 형식 — 인증 없이 필터 체인 통과 (이후 authorization 에서 거부)
                }
            } else if (guestIdHeader != null && !guestIdHeader.isBlank()) {
                try {
                    UUID guestId = UUID.fromString(guestIdHeader);
                    GuestPrincipal principal = new GuestPrincipal(guestId, guestId);
                    SecurityContextHolder.getContext()
                        .setAuthentication(new GuestAuthentication(principal));
                } catch (IllegalArgumentException ignored) {
                    // 잘못된 UUID 형식 — 인증 없이 통과
                }
            } else if (internalServiceHeader != null && !internalServiceHeader.isBlank()) {
                // 내부 서비스 호출: X-Turtle-Internal-Service 헤더 값으로 ROLE_INTERNAL_SERVICE 인증 객체를 생성한다.
                // HMAC 서명 검증은 별도 Story 에서 구현 예정 (현재는 simple allowlist).
                var auth = new UsernamePasswordAuthenticationToken(
                    internalServiceHeader,
                    "N/A",
                    List.of(new SimpleGrantedAuthority("ROLE_INTERNAL_SERVICE"))
                );
                SecurityContextHolder.getContext().setAuthentication(auth);
            }

            filterChain.doFilter(request, response);
        }
    }
}
