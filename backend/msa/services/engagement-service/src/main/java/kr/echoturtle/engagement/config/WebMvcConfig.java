package kr.echoturtle.engagement.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * engagement-service Web MVC 설정.
 *
 * <p>{@link DeprecatedAliasInterceptor} 를 deprecated alias 경로에만 선택적으로 등록하여
 * 신규 경로 요청에 불필요한 헤더가 부착되지 않도록 한다.</p>
 *
 * <p>lifecycle 경로 alias 포함: {@code /start}, {@code /complete}, {@code DELETE /{raidId}}</p>
 *
 * @since 2026-05-17
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final DeprecatedAliasInterceptor deprecatedAliasInterceptor;

    /**
     * Deprecated alias 경로에만 {@link DeprecatedAliasInterceptor} 를 등록한다.
     *
     * @param registry 인터셉터 등록 레지스트리
     * @since 2026-05-17
     */
    @Override
    public void addInterceptors(final InterceptorRegistry registry) {
        registry.addInterceptor(this.deprecatedAliasInterceptor)
                .addPathPatterns(
                        "/api/v1/raids/citizen",        // POST deprecated alias
                        "/api/v1/raids/citizen/**",     // PATCH deprecated alias
                        "/api/v1/raids/my",             // GET deprecated alias
                        "/api/v1/raids/*/start",        // POST activation deprecated alias
                        "/api/v1/raids/*/complete",     // POST completion deprecated alias
                        "/api/v1/raids/*"               // DELETE cancellation deprecated alias (단건 경로)
                );
    }
}
