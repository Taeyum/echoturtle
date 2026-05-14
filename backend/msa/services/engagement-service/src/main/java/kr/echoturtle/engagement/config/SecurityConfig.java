package kr.echoturtle.engagement.config;

import kr.echoturtle.common.security.TrustedHeaderStrippingFilter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * engagement-service 보안 필터 체인 설정.
 *
 * <p>common-security 의 TrustedHeaderStrippingFilter 를 첫 번째 필터로 배치하여
 * Gateway 를 우회한 위조 trusted header 를 제거한다.</p>
 *
 * <p>공개 GET endpoint (raid-records/official, citizen, rankings, badges) 는
 * {@code permitAll} 로 인증을 강제하지 않는다.
 * JwtAuthFilter/GuestSessionFilter 가 SecurityContext 를 채우는 동작은 유지되며,
 * service layer 가 {@code instanceof UserPrincipal} 분기로 RAID_ONLY 가시성 필터를 수행한다.</p>
 *
 * <p>/internal/** 는 반드시 인증이 필요하다.
 * Calico/NetworkPolicy 는 defense-in-depth 로만 사용한다.</p>
 *
 * @since 2026-05-11
 */
@Configuration
@EnableMethodSecurity
@ConditionalOnWebApplication(type = Type.SERVLET)
public class SecurityConfig {

    /**
     * HTTP 보안 필터 체인을 구성한다.
     *
     * @param http        HttpSecurity 빌더
     * @param stripFilter TrustedHeaderStrippingFilter 빈
     * @return 구성된 {@link SecurityFilterChain}
     * @throws Exception 설정 실패 시
     * @since 2026-05-11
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
                        // internal/** — InternalHmacAuthenticationFilter 가 서비스 간 HMAC 검증 (다음 단계 추가)
                        .requestMatchers("/internal/**").authenticated()
                        // 공개 read endpoint — auth_contract = public + optional auth context.
                        // SecurityContext 채움은 유지되며, service layer 가 가시성 필터를 분기한다.
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/raid-records/official",
                                "/api/v1/raid-records/official/{raidId}",
                                "/api/v1/raid-records/official/{raidId}/trash-photos",
                                "/api/v1/raid-records/citizen",
                                "/api/v1/raid-records/citizen/{raidId}",
                                "/api/v1/rankings/cumulative",
                                "/api/v1/turtle-stats/ranking",
                                "/api/v1/badges",
                                // robot-collection 집계 공개 조회
                                "/api/v1/raids/{raidId}/trash-summary"
                        ).permitAll()
                        // 그 외 모든 endpoint 는 인증 필요
                        .anyRequest().authenticated()
                );
        return http.build();
    }

    /**
     * TrustedHeaderStrippingFilter 가 등록되지 않은 경우 no-op fallback 을 등록한다.
     *
     * @return no-op {@link TrustedHeaderStrippingFilter}
     * @since 2026-05-11
     */
    @Bean
    @ConditionalOnMissingBean
    public TrustedHeaderStrippingFilter trustedHeaderStrippingFilter() {
        return new TrustedHeaderStrippingFilter();
    }
}
