package kr.echoturtle.monolithicapp.auth.infrastructure.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 테스트 JWT 발급 엔드포인트 전용 SecurityFilterChain.
 *
 * @since 2026-05-04
 */
@Profile("dev & test-auth")
@ConditionalOnProperty(prefix = "app.test.auth", name = "enabled", havingValue = "true")
@Configuration
public class TestAuthSecurityConfig {

    /**
     * 테스트 JWT 발급 경로만 별도 체인으로 처리한다.
     *
     * @param http HttpSecurity builder
     * @return 테스트 인증 전용 SecurityFilterChain
     * @throws Exception Security builder 예외
     */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public SecurityFilterChain testAuthSecurityFilterChain(final HttpSecurity http) throws Exception {
        return http
                .securityMatcher("/test/auth/**")
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/test/auth/token").permitAll()
                        .anyRequest().denyAll())
                .build();
    }
}
