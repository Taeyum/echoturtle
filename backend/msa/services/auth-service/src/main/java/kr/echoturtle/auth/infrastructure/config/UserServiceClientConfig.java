package kr.echoturtle.auth.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * user-service 내부 API 호출용 {@link RestClient} 빈 설정.
 *
 * <p>profile 별 {@code auth-service.user-service.base-url} 값을 사용하여
 * local 에서는 {@code http://localhost:8082}, prod 에서는 {@code http://user-service:8080} 을 바라본다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
public class UserServiceClientConfig {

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
        return RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }
}
