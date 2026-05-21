package kr.echoturtle.user.config;

import kr.echoturtle.common.security.GuestAuthentication;
import kr.echoturtle.common.security.GuestPrincipal;
import kr.echoturtle.common.security.TrustedHeaders;
import kr.echoturtle.common.security.TrustedHeaderStrippingFilter;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;

/**
 * user-service 보안 설정.
 *
 * <p>Gateway가 발급한 TrustedHeader (X-User-Id, X-User-Role 등)를 읽어
 * SecurityContext에 인증 객체를 주입하는 필터 체인을 구성한다.
 * {@code /internal/**}는 현재 {@code X-Turtle-Internal-Service} 헤더 allowlist 기반으로 인증한다 —
 * HMAC 서명 검증은 후속 작업에서 구현 예정. 운영에서는 k3s NetworkPolicy 로 외부 트래픽 차단이 병행되어야 한다.</p>
 *
 * <p>필터 실행 순서:
 * <ol>
 *   <li>{@link TrustedHeaderStrippingFilter} — 외부 위조 헤더 제거 (opt-in)</li>
 *   <li>{@code TrustedHeaderAuthFilter} — Gateway 발급 헤더로 SecurityContext 주입</li>
 * </ol>
 * </p>
 *
 * <p>예외 처리:
 * <ul>
 *   <li>{@code authenticationEntryPoint} — 미인증 요청에 401 ProblemDetail 응답</li>
 *   <li>{@code accessDeniedHandler} — 권한 부족 요청에 403 ProblemDetail 응답
 *       ({@code requestMatchers().hasRole(...)} 규칙 실패 시)</li>
 * </ul>
 * </p>
 *
 * @since 2026-05-10
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * user-service 보안 필터 체인을 구성한다.
     *
     * @param http HttpSecurity 빌더
     * @return 구성된 {@link SecurityFilterChain}
     * @throws Exception 설정 오류 시
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .addFilterBefore(new TrustedHeaderAuthFilter(), UsernamePasswordAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health/**", "/actuator/health").permitAll()
                .requestMatchers("/actuator/info").permitAll()
                .requestMatchers("/internal/**").hasRole("INTERNAL_SERVICE")
                .requestMatchers("/api/v1/admin/**").hasAnyRole("ADMIN", "SUPER_ADMIN")
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                    response.setContentType("application/problem+json");
                    response.setCharacterEncoding("UTF-8");
                    response.getWriter().write(
                        """
                        {"type":"about:blank","status":401,"title":"Unauthorized",
                         "detail":"인증이 필요합니다."}
                        """);
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(HttpStatus.FORBIDDEN.value());
                    response.setContentType("application/problem+json");
                    response.setCharacterEncoding("UTF-8");
                    response.getWriter().write(
                        """
                        {"type":"about:blank","status":403,"title":"Forbidden",
                         "detail":"해당 리소스에 대한 접근 권한이 없습니다."}
                        """);
                })
            );
        return http.build();
    }

    /**
     * Gateway 발급 TrustedHeader를 읽어 SecurityContext에 인증 객체를 주입하는 필터.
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
                    // 잘못된 UUID 형식 — 인증 없이 필터 체인 통과 (이후 authorizaton에서 거부)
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
                // HMAC 서명 검증은 별도 Story에서 구현 예정 (현재는 simple allowlist).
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
