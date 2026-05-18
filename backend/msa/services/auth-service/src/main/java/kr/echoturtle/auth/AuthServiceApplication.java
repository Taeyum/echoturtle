package kr.echoturtle.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * auth-service 스프링 부트 진입점.
 *
 * <p>JWT 발급/검증, OAuth 콜백 처리, Refresh Token Rotation 을 담당하는 독립 MSA 서비스이다.
 * local profile 에서만 Eureka Discovery Client 를 활성화한다.
 * JPA Auditing 은 {@link kr.echoturtle.auth.infrastructure.config.JpaAuditingConfig} 에서 활성화한다.</p>
 *
 * <p>{@code @EnableJpaRepositories} 와 {@code @EntityScan} 을 명시적으로 선언한다.
 * MongoDB/Redis 등 다른 Spring Data 스토어가 클래스패스에 존재할 때 자동 분류가
 * 실패하면서 {@code RefreshTokenFamilyRepository} 가 bean 등록되지 않는 사례가 있어
 * JPA 베이스 패키지를 고정한다.</p>
 *
 * @since 2026-05-10
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
@EnableJpaRepositories(basePackages = "kr.echoturtle.auth.infrastructure.persistence")
@EntityScan(basePackages = "kr.echoturtle.auth.domain")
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
