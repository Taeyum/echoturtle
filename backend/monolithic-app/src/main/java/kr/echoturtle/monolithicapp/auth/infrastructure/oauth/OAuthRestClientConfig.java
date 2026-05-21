package kr.echoturtle.monolithicapp.auth.infrastructure.oauth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * OAuth 공용 {@link RestClient} 빈 구성.
 *
 * <p>KakaoOAuthClient/GoogleOAuthClient 가 공유하는 단일 RestClient 빈을 제공한다.
 * connection timeout 3초, read timeout 5초를 적용한다.</p>
 *
 * @since 2026-04-23
 */
@Configuration
public class OAuthRestClientConfig {

    /**
     * OAuth provider 호출용 RestClient 빈을 생성한다.
     *
     * <p>connection timeout 3,000ms, read timeout 5,000ms를 설정한다.</p>
     *
     * @return RestClient 인스턴스
     */
    @Bean
    public RestClient oauthRestClient() {
        final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3_000);
        factory.setReadTimeout(5_000);
        return RestClient.builder().requestFactory(factory).build();
    }
}
