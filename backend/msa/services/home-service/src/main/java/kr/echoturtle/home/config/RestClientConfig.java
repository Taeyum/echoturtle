package kr.echoturtle.home.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * cross-service RestClient 빈 설정.
 *
 * <p>robot-collection-service 호출 전용 {@link RestClient} 를 구성하며,
 * connect/read timeout 3초를 적용한다.</p>
 *
 * @since 2026-05-17
 */
@Configuration
public class RestClientConfig {

    /**
     * robot-collection-service 호출용 {@link RestClient} 빈을 생성한다.
     *
     * @param baseUrl robot-collection-service base URL ({@code robot-collection-service.base-url})
     * @return 구성된 {@link RestClient}
     * @since 2026-05-17
     */
    @Bean
    public RestClient robotCollectionRestClient(
            @Value("${robot-collection-service.base-url:http://robot-collection-service:8089}") final String baseUrl
    ) {
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(buildClientHttpRequestFactory())
                .build();
    }

    private SimpleClientHttpRequestFactory buildClientHttpRequestFactory() {
        final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(3000);
        return factory;
    }
}
