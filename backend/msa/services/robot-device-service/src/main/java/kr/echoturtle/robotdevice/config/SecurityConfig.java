package kr.echoturtle.robotdevice.config;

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
 * robot-device-service 보안 필터 체인 설정.
 *
 * <p>common-security 의 TrustedHeaderStrippingFilter 를 첫 번째 필터로 배치하여
 * Gateway 를 우회한 위조 trusted header 를 제거한다.</p>
 * <p>JWT 검증은 Gateway 가 수행하므로 robot-device-service 는 신뢰 헤더를 그대로 사용한다.</p>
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
                        // 그 외 모든 endpoint 는 인증 필요
                        .anyRequest().authenticated()
                );
        return http.build();
    }

    /**
     * TrustedHeaderStrippingFilter 가 등록되지 않은 경우 no-op fallback 을 등록한다.
     *
     * @return no-op {@link TrustedHeaderStrippingFilter}
     */
    @Bean
    @ConditionalOnMissingBean
    public TrustedHeaderStrippingFilter trustedHeaderStrippingFilter() {
        return new TrustedHeaderStrippingFilter();
    }
}
