package kr.echoturtle.home;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * home-service Spring Boot 애플리케이션 진입점.
 *
 * <p>BFF(Backend for Frontend) 역할을 수행하는 홈 화면 전용 서비스다.
 * 독립 도메인 스키마를 소유하지 않으며,
 * WebClient를 통해 하위 서비스의 데이터를 조합하여 클라이언트에 제공한다.</p>
 *
 * <p>JPA/Flyway 의존성을 포함하지 않으므로
 * {@code spring.jpa.open-in-view}, {@code spring.flyway} 설정이 불필요하다.</p>
 *
 * @since 2026-05-16
 */
@SpringBootApplication
@EnableDiscoveryClient
public class HomeServiceApplication {

    /**
     * 애플리케이션을 시작한다.
     *
     * @param args 커맨드라인 인수
     */
    public static void main(final String[] args) {
        SpringApplication.run(HomeServiceApplication.class, args);
    }
}
