package kr.echoturtle.chatmedia.infrastructure.projection;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * engagement-service 내부 API 호출용 {@link RestClient} 빈을 등록한다.
 *
 * <p>{@code chat-media.engagement-service.enabled=true} (기본값) 인 경우에만 활성화된다.
 * 테스트 환경에서 {@code false} 로 설정하면 {@link NoopEngagementInternalClientAdapter} 가 대체한다.</p>
 *
 * @since 2026-05-21
 */
@Configuration
@ConditionalOnProperty(name = "chat-media.engagement-service.enabled", havingValue = "true", matchIfMissing = true)
public class EngagementServiceRestClientConfig {

    /**
     * engagement-service 내부 API 호출용 {@link RestClient} 를 생성한다.
     *
     * <p>connect timeout 1초, read timeout 500ms 로 제한하여 engagement 장애 시 사진 업로드
     * 흐름이 과도하게 지연되는 것을 방지한다.</p>
     *
     * @param baseUrl engagement-service base URL ({@code chat-media.engagement-service.base-url})
     * @return 구성된 {@link RestClient}
     * @since 2026-05-21
     */
    @Bean(name = "engagementServiceRestClient")
    public RestClient engagementServiceRestClient(
            @Value("${chat-media.engagement-service.base-url}") final String baseUrl
    ) {
        final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1_000);
        factory.setReadTimeout(500);

        return RestClient.builder()
                .requestFactory(factory)
                .baseUrl(baseUrl)
                .defaultHeader("X-Turtle-Internal-Service", "chat-media-service")
                .build();
    }
}
