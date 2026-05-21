package kr.echoturtle.monolithicapp.iot.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * IoT 미디어 업로드 엔드포인트({@code /api/v1/iot/media/**}) 전용 SecurityFilterChain.
 *
 * <p>{@code common/security/SecurityConfig} 의 글로벌 JWT 체인과 분리된 별도 체인.
 * {@code @Order(1)} 로 글로벌 체인(default LOWEST_PRECEDENCE) 보다 먼저 평가되어,
 * IoT 미디어 경로만 가로채서 {@link IotApiKeyAuthFilter} 로 API key 인증을 수행한다.</p>
 *
 * <p>이 설정은 auth 패키지의 글로벌 보안 체인을 일절 변경하지 않는다.</p>
 *
 * @since 2026-05
 */
@Configuration
public class IotApiKeySecurityConfig {

    private static final String IOT_MEDIA_PATH = "/api/v1/iot/media/**";

    /** 환경변수 {@code IOT_API_KEY} 에서 주입. 누락되면 빈 문자열로 fallback 되어 모든 요청 거부. */
    @Value("${IOT_API_KEY:}")
    private String iotApiKey;

    /**
     * IoT 미디어 엔드포인트 전용 SecurityFilterChain.
     *
     * <p>securityMatcher 로 {@code /api/v1/iot/media/**} 만 잡고, CSRF/세션/폼로그인 다 비활성,
     * JWT 필터 위치에 {@link IotApiKeyAuthFilter} 를 끼운다.</p>
     */
    @Bean
    @Order(1)
    public SecurityFilterChain iotMediaSecurityFilterChain(final HttpSecurity http) throws Exception {
        http
                .securityMatcher(IOT_MEDIA_PATH)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(reg -> reg
                        .requestMatchers(HttpMethod.GET, IOT_MEDIA_PATH).permitAll()
                        .anyRequest().authenticated())
                .addFilterAt(new IotApiKeyAuthFilter(this.iotApiKey), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * Spring Boot 가 OncePerRequestFilter 빈을 자동 등록하지 않도록 disabled-FilterRegistrationBean 으로 감싼다.
     *
     * <p>{@link IotApiKeyAuthFilter} 는 SecurityFilterChain 안에서만 동작해야 하며,
     * 서블릿 컨테이너의 기본 필터 체인에 자동 등록되면 모든 요청에 적용돼 다른 엔드포인트를 깨뜨린다.
     * 그런데 이 필터는 직접 Bean 등록을 안 하므로 (체인 안에서 {@code new ...} 로 인스턴스화) 별도 disable
     * 처리 불필요. 본 메서드는 향후 누군가 {@code @Component} 로 등록할 때 안전망을 두기 위한 자리.</p>
     */
    @Bean
    public FilterRegistrationBean<IotApiKeyAuthFilter> iotApiKeyFilterDisabledRegistration() {
        final FilterRegistrationBean<IotApiKeyAuthFilter> registration =
                new FilterRegistrationBean<>(new IotApiKeyAuthFilter(this.iotApiKey));
        registration.setEnabled(false);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
