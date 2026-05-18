package kr.echoturtle.robotcollection.config;

import kr.echoturtle.common.security.TrustedHeaderStrippingFilter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * robot-collection-service 보안 필터 체인 설정.
 *
 * <p>common-security 의 {@link TrustedHeaderStrippingFilter}를 첫 번째 필터로 배치하여
 * Gateway를 우회한 위조 trusted header를 제거한다.</p>
 *
 * <p>JWT 검증은 Gateway가 수행하므로 robot-collection-service는 신뢰 헤더를 그대로 사용한다.
 * {@code /internal/test-fixture/**}는 local 전용 픽스처 경로로 permitAll 이 적용된다
 * (Gateway 라우트 외부이므로 외부 노출이 없으며, {@code @Profile("local")} Bean 으로 이중 격리된다).
 * {@code /internal/raids/**}는 engagement-service cross-service 호출 전용으로 permitAll 허용하며
 * k8s NetworkPolicy 로 외부 노출을 차단한다.
 * 그 외 {@code /internal/**}는 반드시 인증이 필요하다.
 * Calico/NetworkPolicy는 defense-in-depth로만 사용한다.</p>
 *
 * @since 2026-05-12
 */
@Configuration
@EnableMethodSecurity
@ConditionalOnWebApplication(type = Type.SERVLET)
public class SecurityConfig {

    /**
     * HTTP 보안 필터 체인을 구성한다.
     *
     * <p>필터 순서: TrustedHeaderStrippingFilter → (Gateway 신뢰 헤더 기반 인증)</p>
     *
     * @param http        HttpSecurity 빌더
     * @param stripFilter TrustedHeaderStrippingFilter 빈
     * @return 구성된 {@link SecurityFilterChain}
     * @throws Exception 설정 실패 시
     * @since 2026-05-12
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
                        // Actuator 헬스 — k8s liveness/readiness probe
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers("/actuator/info").permitAll()
                        // Prometheus scrape
                        .requestMatchers("/actuator/prometheus").permitAll()
                        // local 전용 테스트 픽스처 — Gateway 라우트 외부, @Profile("local") Bean 이중 격리
                        .requestMatchers("/internal/test-fixture/**").permitAll()
                        // engagement-service cross-service 호출 — Gateway 를 경유하지 않으므로
                        // trusted header 가 없어 authenticated() 를 충족할 수 없다.
                        // k8s NetworkPolicy 로 서비스 간 직통 호출만 허용하여 외부 노출을 차단한다.
                        .requestMatchers("/internal/raids/**").permitAll()
                        // today-stats — monolithic permitAll 정합 (FE 직접 호출 endpoint)
                        // /api/v1/robot-collections/today-stats 는 monolithic-app path alias
                        .requestMatchers(
                                "/api/v1/collections/today-stats",
                                "/api/v1/robot-collections/today-stats"
                        ).permitAll()
                        // cumulative/official-count — home-service cross-service 호출 (인증 없이 호출 가능)
                        .requestMatchers("/api/v1/collections/cumulative/official-count").permitAll()
                        // heatmaps — read model 기반 공개 endpoint (FE 직접 호출, monolithic permitAll 정합)
                        .requestMatchers("/api/v1/heatmaps/**").permitAll()
                        // internal/** — 서비스 간 내부 호출 (HMAC 인증 적용 예정)
                        .requestMatchers("/internal/**").authenticated()
                        // 그 외 모든 endpoint는 인증 필요
                        .anyRequest().authenticated()
                );
        return http.build();
    }

    /**
     * TrustedHeaderStrippingFilter가 등록되지 않은 경우 no-op fallback을 등록한다.
     *
     * @return no-op {@link TrustedHeaderStrippingFilter}
     * @since 2026-05-12
     */
    @Bean
    @ConditionalOnMissingBean
    public TrustedHeaderStrippingFilter trustedHeaderStrippingFilter() {
        return new TrustedHeaderStrippingFilter();
    }
}
