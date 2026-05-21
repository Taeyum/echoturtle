package kr.echoturtle.chatmedia.config;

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
 * <p>{@code SecurityConfig} 의 글로벌 JWT 체인과 분리된 별도 체인.
 * {@code @Order(1)} 로 글로벌 체인(default LOWEST_PRECEDENCE) 보다 먼저 평가되어,
 * IoT 미디어 경로만 가로채서 {@link IotApiKeyAuthFilter} 로 API key 인증을 수행한다.</p>
 *
 * <p>이 설정은 {@code SecurityConfig} 의 글로벌 보안 체인을 일절 변경하지 않는다.</p>
 *
 * @since 2026-05
 */
@Configuration
public class IotApiKeySecurityConfig {

    private static final String IOT_MEDIA_PATH = "/api/v1/iot/media/**";

    /**
     * 환경변수 {@code IOT_API_KEY} 에서 주입한다.
     * 누락되면 빈 문자열로 fallback 되어 모든 POST/PUT/DELETE 요청이 거부된다.
     */
    @Value("${iot.api.key:}")
    private String iotApiKey;

    /**
     * IoT 미디어 엔드포인트 전용 SecurityFilterChain 을 구성한다.
     *
     * <p>securityMatcher 로 {@code /api/v1/iot/media/**} 만 잡고, CSRF/세션/폼로그인 을 비활성화한다.
     * GET 은 permitAll, POST/PUT/DELETE 는 {@link IotApiKeyAuthFilter} 통과 후 authenticated 를 요구한다.</p>
     *
     * @param http HttpSecurity 빌더
     * @return 구성된 {@link SecurityFilterChain}
     * @throws Exception 설정 실패 시
     * @since 2026-05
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
     * Spring Boot 가 {@link IotApiKeyAuthFilter} 인스턴스를 서블릿 컨테이너에 자동 등록하지 않도록
     * 비활성화된 {@link FilterRegistrationBean} 을 등록한다.
     *
     * <p>이 필터는 SecurityFilterChain 안에서 {@code new ...} 로 인스턴스화되어 동작하며,
     * 서블릿 기본 필터 체인에 자동 등록되면 모든 요청에 적용되어 다른 엔드포인트를 깨뜨린다.
     * 향후 {@code @Component} 로 실수 등록될 때 안전망 역할을 한다.</p>
     *
     * @return 비활성화된 FilterRegistrationBean
     * @since 2026-05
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
