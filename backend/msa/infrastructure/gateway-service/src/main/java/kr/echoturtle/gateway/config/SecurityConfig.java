package kr.echoturtle.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

/**
 * Gateway SecurityWebFilterChain 설정.
 *
 * <p>실제 JWT 인증 판단은 {@link kr.echoturtle.gateway.filter.JwtAuthGlobalFilter} 가 담당하므로
 * Spring Security DSL 레벨에서는 경로별 공개 허용 여부만 선언한다.</p>
 *
 * <ul>
 *   <li>local 프로파일: {@code /actuator/health}, {@code /actuator/info} 인증 없이 허용,
 *       나머지 경로도 permitAll (인증은 JwtAuthGlobalFilter 위임)</li>
 *   <li>non-local 프로파일: local 과 동일하게 Spring Security 레벨에서는 전 경로 permitAll.
 *       인증은 {@link kr.echoturtle.gateway.filter.JwtAuthGlobalFilter} 에 위임한다
 *       (cookie 기반 인증 패턴 정합)</li>
 * </ul>
 *
 * @since 2026-05-14
 */
@Configuration
public class SecurityConfig {

    /**
     * local 프로파일용 SecurityWebFilterChain을 등록한다.
     *
     * <p>{@code /actuator/health} 와 {@code /actuator/info} 를 인증 없이 허용한다.
     * 나머지 경로는 {@link kr.echoturtle.gateway.filter.JwtAuthGlobalFilter} 에 인증을 위임하므로
     * Spring Security 레벨에서는 permitAll로 통과시킨다.
     * CSRF는 stateless REST Gateway이므로 비활성화한다.</p>
     *
     * @param http ServerHttpSecurity 빌더
     * @return local 환경용 SecurityWebFilterChain
     */
    @Bean
    @Profile("local")
    public SecurityWebFilterChain localSecurityWebFilterChain(final ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers("/actuator/health", "/actuator/info").permitAll()
                        .anyExchange().permitAll()
                )
                .build();
    }

    /**
     * non-local 프로파일용 SecurityWebFilterChain을 등록한다.
     *
     * <p>{@code /actuator/health/**} 와 {@code /actuator/info} 는 k8s liveness/readiness/startup
     * probe 호출용으로 인증 없이 허용한다. 나머지 경로도 Spring Security 레벨에서는 permitAll 로 통과시키며,
     * 인증은 {@link kr.echoturtle.gateway.filter.JwtAuthGlobalFilter} 에 위임한다.
     * FE 가 cookie 기반 인증을 사용하므로 oauth2ResourceServer JWT 검증은 적용하지 않는다.</p>
     *
     * @param http ServerHttpSecurity 빌더
     * @return non-local 환경용 SecurityWebFilterChain
     */
    @Bean
    @Profile("!local")
    public SecurityWebFilterChain defaultSecurityWebFilterChain(final ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        .anyExchange().permitAll()
                )
                .build();
    }
}
