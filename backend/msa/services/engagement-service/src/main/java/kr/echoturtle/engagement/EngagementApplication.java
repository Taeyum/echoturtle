package kr.echoturtle.engagement;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * engagement-service Spring Boot 애플리케이션 진입점.
 *
 * <p>레이드·참여·거북이 통계·뱃지 등 사용자 참여(Engagement) 도메인을
 * 단독으로 소유하는 MSA 서비스다.</p>
 *
 * <p>JPA Auditing({@code @EnableJpaAuditing})은 {@code JpaConfig}에서
 * 활성화한다 — {@code @DataJpaTest} 슬라이스 테스트와의 빈 충돌 방지를 위해 분리한다.</p>
 *
 * <p>{@code @EntityScan} / {@code @EnableJpaRepositories} 는 {@code JpaScanConfig} 에서
 * engagement 도메인·persistence 패키지로 한정 선언한다. {@code @WebMvcTest} 슬라이스 테스트는
 * {@code TypeExcludeFilter} 로 {@code JpaScanConfig} 를 제외하여 JPA 스캔 설정이 비활성화되므로
 * 슬라이스 컨텍스트 로드가 안전하다.</p>
 *
 * <p>{@code @EnableScheduling} — {@link kr.echoturtle.common.event.PollingOutboxRelay}
 * Outbox 폴링 스케줄러 활성화.</p>
 *
 * @since 2026-05-11
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
public class EngagementApplication {

    /**
     * 애플리케이션을 시작한다.
     *
     * @param args 커맨드라인 인수
     */
    public static void main(final String[] args) {
        SpringApplication.run(EngagementApplication.class, args);
    }
}
