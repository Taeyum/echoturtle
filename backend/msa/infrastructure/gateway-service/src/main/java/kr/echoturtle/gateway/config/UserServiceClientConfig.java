package kr.echoturtle.gateway.config;

import kr.echoturtle.gateway.client.UserServiceClient;
import kr.echoturtle.gateway.client.WebClientUserServiceClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * UserServiceClient WebClient 빈을 등록한다.
 *
 * <p>User Service 기반 URL은 {@code gateway.user-service.base-url} 프로퍼티로 외부화된다.
 * prod 환경에서는 K8s Service DNS (http://user-service:8080),
 * local 환경에서는 Eureka lb://user-service 또는 직접 호스트를 사용한다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
public class UserServiceClientConfig {

    /**
     * User Service를 호출하는 WebClient 기반 클라이언트를 등록한다.
     *
     * @param baseUrl User Service 기반 URL (환경변수 USER_SERVICE_URL 또는 기본값 lb://user-service)
     * @return WebClientUserServiceClient 인스턴스
     */
    @Bean
    public UserServiceClient userServiceClient(
            @Value("${gateway.user-service.base-url:lb://user-service}") final String baseUrl) {
        final WebClient webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .build();
        return new WebClientUserServiceClient(webClient);
    }
}
