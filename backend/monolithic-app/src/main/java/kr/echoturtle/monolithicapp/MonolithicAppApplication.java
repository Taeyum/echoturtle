package kr.echoturtle.monolithicapp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 쓰레기 거북이 모놀리식 데모 앱 진입점.
 *
 * <ul>
 *   <li>JPA Auditing: BaseEntity의 createdAt/updatedAt 자동 채움</li>
 *   <li>Async: ApplicationEventPublisher의 {@code @Async} 리스너 활성화</li>
 *   <li>Scheduling: RankingSnapshotScheduler 등 {@code @Scheduled} 활성화</li>
 *   <li>ConfigurationPropertiesScan: {@code kr.echoturtle.monolithicapp} 하위 {@code @ConfigurationProperties} 자동 등록</li>
 * </ul>
 *
 * @since 2026-04-23
 */
@SpringBootApplication
@EnableJpaAuditing
@EnableAsync
@EnableScheduling
@ConfigurationPropertiesScan(basePackages = "kr.echoturtle.monolithicapp")
public class MonolithicAppApplication {

    public static void main(final String[] args) {
        SpringApplication.run(MonolithicAppApplication.class, args);
    }
}
