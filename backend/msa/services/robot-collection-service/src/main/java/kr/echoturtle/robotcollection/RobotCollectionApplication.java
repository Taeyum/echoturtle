package kr.echoturtle.robotcollection;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * robot-collection-service Spring Boot 애플리케이션 진입점.
 *
 * <p>로봇 자동 수거 및 시민 신고 수거 이벤트를 소유하는 MSA 서비스다.
 * {@code robot_collection} 스키마를 단독으로 소유하며,
 * 수거 이벤트(collection_events) 기록과 히트맵 집계를 담당한다.</p>
 *
 * <p>JPA Auditing 및 EntityScan 설정은 별도 {@code JpaConfig}에서 선언하여
 * {@code @DataJpaTest} 슬라이스 테스트와의 빈 충돌을 방지한다.</p>
 *
 * @since 2026-05-11
 */
@SpringBootApplication
@EnableDiscoveryClient
public class RobotCollectionApplication {

    /**
     * 애플리케이션을 시작한다.
     *
     * @param args 커맨드라인 인수
     */
    public static void main(final String[] args) {
        SpringApplication.run(RobotCollectionApplication.class, args);
    }
}
