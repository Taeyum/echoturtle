package kr.echoturtle.user.config;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * auth-service 내부 호출용 RestClient 설정.
 *
 * <p>역할 변경 후 RT revoke 동기 호출에 사용된다.
 * 타임아웃: connect 2초, read 3초 (ADR-970 §5 1층 방어 3초 timeout).</p>
 *
 * @since 2026-05-19
 */
@Configuration
public class AuthServiceClientConfig {

    /**
     * auth-service 내부 호출용 RestClient 빈을 생성한다.
     *
     * @param authServiceUrl auth-service base URL (기본: http://auth-service)
     * @return 구성된 {@link RestClient}
     * @since 2026-05-19
     */
    @Bean
    public RestClient authServiceClient(
            @Value("${echoturtle.auth-service.base-url:http://auth-service}") final String authServiceUrl
    ) {
        final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofSeconds(2).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(3).toMillis());

        return RestClient.builder()
                .baseUrl(authServiceUrl)
                .requestFactory(factory)
                .build();
    }
}
