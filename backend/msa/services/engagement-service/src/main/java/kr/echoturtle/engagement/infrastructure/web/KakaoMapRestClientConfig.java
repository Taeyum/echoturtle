package kr.echoturtle.engagement.infrastructure.web;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Kakao 지도 static 이미지 proxy 전용 {@link RestClient} 빈 설정.
 *
 * <p>ShareMapImageController 가 외부 Kakao 도메인({@code *.daum.net})으로 이미지를 프록시할 때
 * baseUrl 없이 요청 URI 를 그대로 사용하는 범용 RestClient 가 필요하다.
 * user-service 호출에 사용하는 {@link UserLookupRestClient} 의 RestClient 와 격리하기 위해
 * {@code "kakaoMapRestClient"} qualifier 를 부여한다.</p>
 *
 * @since 2026-05-18
 */
@Configuration
public class KakaoMapRestClientConfig {

    /**
     * Kakao 지도 이미지 프록시 전용 {@link RestClient} 빈을 등록한다.
     *
     * @param builder Spring 자동 구성 {@link RestClient.Builder}
     * @return baseUrl 없는 범용 RestClient
     * @since 2026-05-18
     */
    @Bean
    @Qualifier("kakaoMapRestClient")
    public RestClient kakaoMapRestClient(final RestClient.Builder builder) {
        return builder.build();
    }
}
