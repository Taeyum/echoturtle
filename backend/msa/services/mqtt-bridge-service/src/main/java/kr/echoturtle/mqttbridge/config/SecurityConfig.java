package kr.echoturtle.mqttbridge.config;

import kr.echoturtle.common.security.TrustedHeaderStrippingFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * mqtt-bridge-service 보안 설정.
 *
 * <p>외부 노출 REST endpoint 가 없으므로 Actuator 헬스 체크만 허용하고
 * 모든 요청을 차단하는 최소 권한 필터 체인을 구성한다.
 * 이벤트 처리는 Kafka Consumer / MQTT Subscriber 가 담당하며
 * HTTP 요청으로 도달하는 경우는 내부 운영 트래픽에만 해당한다.</p>
 *
 * <p>Gateway 경유 내부 서비스 호출은 X-Turtle-Internal 헤더 검증이 필요하다.
 * {@link TrustedHeaderStrippingFilter} 는 opt-in 설정으로 비활성화 상태를 유지한다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * mqtt-bridge-service 보안 필터 체인을 구성한다.
     *
     * <p>REST Controller 가 없으므로 Actuator 헬스 엔드포인트만 허용한다.
     * 그 외 모든 HTTP 요청은 401로 거부한다.</p>
     *
     * @param http HttpSecurity 빌더
     * @return 구성된 {@link SecurityFilterChain}
     * @throws Exception 설정 오류 시
     */
    @Bean
    public SecurityFilterChain securityFilterChain(final HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health/**", "/actuator/health").permitAll()
                .requestMatchers("/actuator/info").permitAll()
                .requestMatchers("/actuator/prometheus").permitAll()
                .anyRequest().denyAll()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                    response.setContentType("application/problem+json");
                    response.getWriter().write(
                        """
                        {"type":"about:blank","status":401,"title":"Unauthorized",
                         "detail":"인증이 필요합니다."}
                        """);
                })
            );
        return http.build();
    }
}
