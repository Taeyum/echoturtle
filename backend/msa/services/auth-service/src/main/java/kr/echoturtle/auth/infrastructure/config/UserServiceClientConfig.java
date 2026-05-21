package kr.echoturtle.auth.infrastructure.config;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * user-service 내부 API 호출용 {@link RestClient} 빈 설정.
 *
 * <p>profile 별 {@code auth-service.user-service.base-url} 값을 사용하여
 * local 에서는 {@code http://localhost:8082}, prod 에서는 {@code http://user-service:8080} 을 바라본다.</p>
 *
 * <p>connect/read timeout 을 명시적으로 설정하여 user-service 장애 시 호출 thread 가
 * 무한정 묶이지 않도록 한다. timeout 초과는 {@link org.springframework.web.client.ResourceAccessException}
 * 으로 표출되며, {@code WebClientUserServiceClient} 에서 fail-closed 로 변환된다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
public class UserServiceClientConfig {

    private static final Duration CONNECT_TIMEOUT = Duration.ofMillis(500);
    private static final Duration READ_TIMEOUT = Duration.ofMillis(800);

    /**
     * user-service 호출용 {@link RestClient} 빈을 생성한다.
     *
     * @param baseUrl user-service base URL ({@code auth-service.user-service.base-url})
     * @return 구성된 {@link RestClient}
     */
    @Bean
    public RestClient userServiceRestClient(
            @Value("${auth-service.user-service.base-url:http://localhost:8082}") final String baseUrl
    ) {
        final ClientHttpRequestFactorySettings settings = ClientHttpRequestFactorySettings.defaults()
                .withConnectTimeout(CONNECT_TIMEOUT)
                .withReadTimeout(READ_TIMEOUT);
        final ClientHttpRequestFactory requestFactory = ClientHttpRequestFactoryBuilder.detect().build(settings);
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}
