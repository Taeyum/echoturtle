package kr.echoturtle.auth.infrastructure.config;

import kr.echoturtle.common.security.TrustedHeaderStrippingFilter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * auth-service 보안 필터 체인 설정.
 *
 * <p>common-security 의 TrustedHeaderStrippingFilter 를 첫 번째 필터로 배치하여
 * Gateway 를 우회한 위조 trusted header 를 제거한다.
 * JWT 검증은 Gateway 가 수행하므로 auth-service 는 별도의 JwtAuthFilter 를 두지 않는다.</p>
 *
 * <p>{@code /internal/test-fixture/**} 는 Gateway {@code /api/v1/**} 라우트 외부이므로
 * 외부 노출은 차단된다. Security 체인에서는 permitAll 로 설정하여 서블릿 레벨 인증을 우회한다.
 * 빈 활성 여부는 {@code @Profile("local")} + {@code @ConditionalOnProperty} 로 제어한다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
public class SecurityConfig {

    /**
     * HTTP 보안 필터 체인을 구성한다.
     *
     * @param http        HttpSecurity 빌더
     * @param stripFilter TrustedHeaderStrippingFilter 빈 (optional — 프로퍼티 조건부 등록)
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
                .authorizeHttpRequests(reg -> reg
                        // JWKS 공개키 엔드포인트 — Gateway decoder 가 접근
                        .requestMatchers("/.well-known/jwks.json").permitAll()
                        // Actuator 헬스 — k8s liveness/readiness probe
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers("/actuator/info").permitAll()
                        // Prometheus scrape — local/internal profile 전용 (prod 는 internal scrape)
                        .requestMatchers("/actuator/prometheus").permitAll()
                        // OAuth 콜백 — Gateway 경유 unauthenticated 요청
                        .requestMatchers("/api/v1/auth/oauth/**").permitAll()
                        // Refresh Token 갱신 / 로그아웃 — unauthenticated 허용 (쿠키 기반 자체 검증)
                        .requestMatchers("/api/v1/auth/token/refresh").permitAll()
                        // 게스트 자격 흡수 — Gateway 가 X-User-Id 주입 (USER JWT 검증은 Gateway 담당)
                        .requestMatchers("/api/v1/auth/guest/claim").permitAll()
                        // 테스트 픽스처 — Gateway 라우트 외부이므로 외부 노출 차단, 서블릿 레벨 permitAll
                        .requestMatchers("/internal/test-fixture/**").permitAll()
                        // 내부 서비스 전용 — k3s NetworkPolicy 로 클러스터 외부 접근 차단
                        .requestMatchers("/internal/auth/**").permitAll()
                        // 그 외 모든 endpoint 는 기본 차단 — 신규 endpoint 추가 시 명시 허용 필요
                        .anyRequest().denyAll()
                );
        return http.build();
    }

    /**
     * TrustedHeaderStrippingFilter 가 등록되지 않은 경우 no-op fallback 을 등록한다.
     *
     * <p>local profile 외 환경에서 {@code echoturtle.security.trusted-header-stripping.enabled=false}
     * 인 경우 common-security AutoConfiguration 이 빈을 등록하지 않으므로 fallback 이 필요하다.
     * 이 fallback 은 헤더를 제거하지 않는 투명한 필터이다.</p>
     *
     * @return no-op {@link TrustedHeaderStrippingFilter}
     */
    @Bean
    @ConditionalOnMissingBean
    public TrustedHeaderStrippingFilter trustedHeaderStrippingFilter() {
        return new TrustedHeaderStrippingFilter() {
            @Override
            protected boolean shouldNotFilter(final jakarta.servlet.http.HttpServletRequest request) {
                return true;
            }
        };
    }
}
