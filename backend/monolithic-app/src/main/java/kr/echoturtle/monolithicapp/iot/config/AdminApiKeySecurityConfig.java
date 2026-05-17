package kr.echoturtle.monolithicapp.iot.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 로봇 명령 발신 endpoint({@code /api/v1/iot/robots/**}) 전용 SecurityFilterChain.
 *
 * <p>{@code common/security/SecurityConfig} 의 글로벌 JWT 체인과 분리된 별도 체인.
 * {@code @Order(2)} 로 IoT 미디어 체인({@link IotApiKeySecurityConfig} @Order(1)) 다음에 평가되며,
 * 글로벌 체인보다는 먼저 평가되어 로봇 명령 경로만 가로채서 {@link AdminApiKeyAuthFilter} 로
 * X-Admin-API-Key 헤더 인증을 수행한다.</p>
 *
 * <p>auth 패키지의 글로벌 보안 체인을 일절 변경하지 않는다.</p>
 *
 * @since 2026-05
 */
@Configuration
public class AdminApiKeySecurityConfig {

    private static final String IOT_ROBOTS_PATH = "/api/v1/iot/robots/**";

    /** 환경변수 {@code ADMIN_API_KEY} 에서 주입. 누락되면 빈 문자열 fallback → 모든 요청 거부. */
    @Value("${ADMIN_API_KEY:}")
    private String adminApiKey;

    /**
     * 로봇 명령 endpoint 전용 SecurityFilterChain.
     */
    @Bean
    @Order(2)
    public SecurityFilterChain iotRobotsSecurityFilterChain(final HttpSecurity http) throws Exception {
        http
                .securityMatcher(IOT_ROBOTS_PATH)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(reg -> reg.anyRequest().authenticated())
                .addFilterAt(new AdminApiKeyAuthFilter(this.adminApiKey), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * 서블릿 컨테이너 기본 필터 체인에 자동 등록되지 않도록 안전망.
     *
     * <p>{@link AdminApiKeyAuthFilter} 가 OncePerRequestFilter 라서 Spring Boot 가 자동 등록할
     * 가능성을 차단. 현재 직접 @Component 등록은 안 하지만 미래에 누가 붙일 때 안전망.</p>
     */
    @Bean
    public FilterRegistrationBean<AdminApiKeyAuthFilter> adminApiKeyFilterDisabledRegistration() {
        final FilterRegistrationBean<AdminApiKeyAuthFilter> registration =
                new FilterRegistrationBean<>(new AdminApiKeyAuthFilter(this.adminApiKey));
        registration.setEnabled(false);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
