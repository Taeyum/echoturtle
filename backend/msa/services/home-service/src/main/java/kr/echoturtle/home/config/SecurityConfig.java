package kr.echoturtle.home.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.echoturtle.common.security.TrustedHeaders;
import kr.echoturtle.common.security.UserAuthentication;
import kr.echoturtle.common.security.UserPrincipal;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * home-service 보안 필터 체인 설정.
 *
 * <p><b>신뢰 헤더 인증 모델</b>: Gateway 가 외부 요청에서 X-User-Id, X-Guest-Id
 * trusted header 를 stripping + JWT 검증 후 재주입한다. downstream 인 본 service 의
 * {@link TrustedHeaderAuthFilter} 는 그 헤더를 검증 없이 신뢰하여 SecurityContext 를 채운다.</p>
 *
 * <p><b>운영 환경 보안 전제 (필수)</b>: Gateway(8080) 만 외부 ingress 로 노출.
 * downstream 직접 포트(home 은 8090)는 외부 절대 차단.</p>
 *
 * <p>{@code echoturtle.security.trusted-header-stripping.enabled=false} 가 모든 profile 의 기본값.
 * home-service 는 downstream 으로서 Gateway 가 재주입한 trusted header 를 그대로 신뢰해야 한다.</p>
 *
 * @since 2026-05-18
 */
@Configuration
@EnableMethodSecurity
@ConditionalOnWebApplication(type = Type.SERVLET)
public class SecurityConfig {

    /**
     * HTTP 보안 필터 체인을 구성한다.
     *
     * @param http HttpSecurity 빌더
     * @return 구성된 {@link SecurityFilterChain}
     * @throws Exception 설정 실패 시
     * @since 2026-05-18
     */
    @Bean
    public SecurityFilterChain filterChain(final HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                )
                .addFilterBefore(new TrustedHeaderAuthFilter(), UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(reg -> reg
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers("/actuator/info").permitAll()
                        .requestMatchers("/actuator/prometheus").permitAll()
                        // 홈 composite — monolithic permitAll 정합 (v1/v2 alias, 비로그인 사용자도 접근)
                        .requestMatchers("/api/v1/home/active", "/api/v2/home/active").permitAll()
                        .anyRequest().authenticated()
                );
        return http.build();
    }

    /**
     * Gateway 발급 X-User-Id trusted header 를 읽어 SecurityContext 에 인증 객체를 주입한다.
     *
     * <p>X-User-Id 가 있으면 {@link UserAuthentication} 을 주입한다.
     * 헤더가 없으면 SecurityContext 를 채우지 않는다 — 이후 {@code anyRequest().authenticated()} 가
     * 401 을 반환한다.</p>
     */
    static class TrustedHeaderAuthFilter extends OncePerRequestFilter {

        @Override
        protected void doFilterInternal(
                final HttpServletRequest request,
                final HttpServletResponse response,
                final FilterChain filterChain
        ) throws ServletException, IOException {
            final String userIdHeader = request.getHeader(TrustedHeaders.X_USER_ID);

            if (userIdHeader != null && !userIdHeader.isBlank()) {
                final String role = request.getHeader(TrustedHeaders.X_USER_ROLE);
                final String accountState = request.getHeader(TrustedHeaders.X_ACCOUNT_STATE);
                try {
                    final UUID userId = UUID.fromString(userIdHeader);
                    final UserPrincipal principal = new UserPrincipal(userId, role, accountState, null);
                    SecurityContextHolder.getContext().setAuthentication(new UserAuthentication(principal));
                } catch (final IllegalArgumentException ignored) {
                    // 잘못된 UUID 형식이면 인증 없이 통과하고 authorization 단계에서 거부된다.
                }
            }

            filterChain.doFilter(request, response);
        }
    }
}
