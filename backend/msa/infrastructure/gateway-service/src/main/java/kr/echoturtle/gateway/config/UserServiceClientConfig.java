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
 * <p>User Service 기반 URL은 {@code gateway.user-service.base-url} 프로퍼티로 profile별로 외부화된다.
 * local 환경 기본값은 {@code http://localhost:8082},
 * prod 환경 기본값은 {@code http://user-service:8080} (K8s Service DNS)이다.
 * raw {@code lb://} 스킴은 Spring Cloud Gateway route resolver와 별개로 동작하므로 사용하지 않는다.</p>
 *
 * @since 2026-05-10
 */
@Configuration
public class UserServiceClientConfig {

    /**
     * User Service를 호출하는 WebClient 기반 클라이언트를 등록한다.
     *
     * @param baseUrl User Service 기반 URL (환경변수 USER_SERVICE_URL 또는 profile 기본값)
     * @return WebClientUserServiceClient 인스턴스
     */
    @Bean
    public UserServiceClient userServiceClient(
            @Value("${gateway.user-service.base-url}") final String baseUrl) {
        final WebClient webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .build();
        return new WebClientUserServiceClient(webClient);
    }
}
