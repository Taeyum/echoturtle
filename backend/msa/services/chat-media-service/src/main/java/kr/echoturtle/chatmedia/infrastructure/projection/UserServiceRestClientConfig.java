package kr.echoturtle.chatmedia.infrastructure.projection;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * user-service 내부 API 호출용 {@link RestClient} 빈을 등록한다.
 *
 * <p>{@code chat-media.user-service.enabled=true} (기본값) 인 경우에만 활성화된다.
 * 테스트 환경에서 {@code false} 로 설정하면 {@link NoopUserServiceInternalClient} 가 대체한다.</p>
 *
 * @since 2026-05-19
 */
@Configuration
@ConditionalOnProperty(name = "chat-media.user-service.enabled", havingValue = "true", matchIfMissing = true)
public class UserServiceRestClientConfig {

    /**
     * user-service 내부 API 호출용 {@link RestClient} 를 생성한다.
     *
     * <p>connect timeout 1초, read timeout 500ms 로 제한하여
     * user-service 장애 시 채팅 전송 흐름이 과도하게 지연되는 것을 방지한다.
     * 모든 요청에 {@code X-Turtle-Internal-Service: chat-media-service} 헤더를 자동 주입한다.</p>
     *
     * @param baseUrl user-service base URL ({@code chat-media.user-service.base-url} property)
     * @return 구성된 {@link RestClient}
     * @since 2026-05-19
     */
    @Bean(name = "userServiceRestClient")
    public RestClient userServiceRestClient(
            @Value("${chat-media.user-service.base-url}") final String baseUrl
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
