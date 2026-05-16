package kr.echoturtle.robotcollection.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * cross-service RestClient 빈 설정.
 *
 * <p>engagement-service 호출 전용 {@link RestClient}를 구성하며,
 * connect/read timeout 3초를 적용한다.</p>
 *
 * @since 2026-05-16
 */
@Configuration
public class RestClientConfig {

    /**
     * engagement-service 호출용 {@link RestClient} 빈을 생성한다.
     *
     * @param baseUrl engagement-service base URL ({@code engagement-service.base-url})
     * @return 구성된 {@link RestClient}
     */
    @Bean
    public RestClient engagementRestClient(
            @Value("${engagement-service.base-url:http://engagement-service:8080}") final String baseUrl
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
