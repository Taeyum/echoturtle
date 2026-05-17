package kr.echoturtle.engagement.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * 외부 HTTP 클라이언트 설정.
 *
 * <p>Kakao 지도 이미지 proxy 에 사용하는 {@link RestClient} 빈을 등록한다.
 * 기본 builder 를 사용하여 timeout 은 Spring Boot 기본값을 따른다.</p>
 *
 * @since 2026-05-17
 */
@Configuration
public class WebClientConfig {

    /**
     * 외부 HTTP 요청용 {@link RestClient} 빈을 등록한다.
     *
     * @return 기본 설정 RestClient
     * @since 2026-05-17
     */
    @Bean
    public RestClient restClient() {
        return RestClient.builder().build();
    }
}
