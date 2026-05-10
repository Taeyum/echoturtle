package kr.echoturtle.auth.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * OAuth 외부 HTTP 통신용 RestClient 설정.
 *
 * @since 2026-05-10
 */
@Configuration
public class OAuthRestClientConfig {

    /**
     * OAuth provider 와 통신하는 RestClient 빈을 생성한다.
     *
     * @return 기본 설정 {@link RestClient}
     */
    @Bean
    public RestClient restClient() {
        return RestClient.create();
    }
}
