package kr.echoturtle.home.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * cross-service RestClient 빈 설정.
 *
 * <p>각 downstream service 호출 전용 {@link RestClient} 를 구성하며,
 * connect/read timeout 2초를 적용한다.</p>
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

    /**
     * engagement-service 호출용 {@link RestClient} 빈을 생성한다.
     *
     * @param baseUrl engagement-service base URL ({@code engagement-service.base-url})
     * @return 구성된 {@link RestClient}
     * @since 2026-05-18
     */
    @Bean
    public RestClient engagementRestClient(
            @Value("${engagement-service.base-url:http://engagement-service:8087}") final String baseUrl
    ) {
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(buildClientHttpRequestFactory())
                .build();
    }

    /**
     * robot-device-service 호출용 {@link RestClient} 빈을 생성한다.
     *
     * @param baseUrl robot-device-service base URL ({@code robot-device-service.base-url})
     * @return 구성된 {@link RestClient}
     * @since 2026-05-18
     */
    @Bean
    public RestClient robotDeviceRestClient(
            @Value("${robot-device-service.base-url:http://robot-device-service:8085}") final String baseUrl
    ) {
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(buildClientHttpRequestFactory())
                .build();
    }

    private SimpleClientHttpRequestFactory buildClientHttpRequestFactory() {
        final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(2000);
        return factory;
    }
}
