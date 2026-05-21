package kr.echoturtle.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * auth-service 스프링 부트 진입점.
 *
 * <p>JWT 발급/검증, OAuth 콜백 처리, Refresh Token Rotation 을 담당하는 독립 MSA 서비스이다.
 * local profile 에서만 Eureka Discovery Client 를 활성화한다.
 * JPA Auditing 은 {@link kr.echoturtle.auth.infrastructure.config.JpaAuditingConfig} 에서 활성화한다.</p>
 *
 * <p>JPA 베이스 패키지 명시는 {@link kr.echoturtle.auth.infrastructure.config.JpaRepositoriesConfig}
 * 에서 처리한다. main class 에 두면 {@code @WebMvcTest} slice 환경에서 entityManagerFactory
 * 가 자동 요구되어 슬라이스 테스트가 깨지는 사례가 있어 별도 Configuration 으로 분리했다.</p>
 *
 * @since 2026-05-10
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
public class AuthServiceApplication {

    /**
     * auth-service 를 기동한다.
     *
     * @param args JVM 실행 인자
     */
    public static void main(final String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
