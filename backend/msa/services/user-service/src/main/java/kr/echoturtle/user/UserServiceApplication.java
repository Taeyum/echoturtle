package kr.echoturtle.user;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import kr.echoturtle.user.config.EchoTurtleSecurityProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * user-service Spring Boot 진입점.
 *
 * <p>User 도메인과 Notification 모듈을 포함하는 단일 서비스다.
 * {@link EnableJpaAuditing}은 {@code BaseEntity}의 {@code createdAt}/{@code updatedAt} 자동 관리에 필수다.
 * Spring Data의 {@code AuditingHandler}는 기본적으로 {@code OffsetDateTime}을 지원하지 않으므로
 * {@link DateTimeProvider} bean을 통해 직접 공급한다.</p>
 *
 * @since 2026-05-10
 */
@SpringBootApplication(scanBasePackages = {"kr.echoturtle.user", "kr.echoturtle.notification"})
@EnableDiscoveryClient
@EnableJpaAuditing(dateTimeProviderRef = "offsetDateTimeProvider")
@EnableScheduling
@EnableConfigurationProperties(EchoTurtleSecurityProperties.class)
public class UserServiceApplication {

    /**
     * JPA Auditing에 사용할 OffsetDateTime 공급자 빈.
     *
     * <p>Spring Data의 AuditingHandler는 기본적으로 LocalDateTime을 사용하므로
     * OffsetDateTime을 공급하기 위해 DateTimeProvider를 별도 등록한다.</p>
     *
     * @return UTC 기반 OffsetDateTime 공급자
     */
    @Bean
    public DateTimeProvider offsetDateTimeProvider() {
        return () -> Optional.of(OffsetDateTime.now(ZoneOffset.UTC));
    }

    /**
     * 애플리케이션 진입점.
     *
     * @param args JVM 인수
     */
    public static void main(String[] args) {
        SpringApplication.run(UserServiceApplication.class, args);
    }
}
