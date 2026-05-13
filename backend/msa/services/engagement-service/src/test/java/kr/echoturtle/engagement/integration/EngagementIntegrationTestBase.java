package kr.echoturtle.engagement.integration;

import kr.echoturtle.common.event.OutboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Engagement 서비스 Testcontainers 통합 테스트 베이스 클래스.
 *
 * <p>PostgreSQL 16 + Apache Kafka 4.1 컨테이너를 정적으로 공유하여 테스트 간 재사용한다.
 * {@link DynamicPropertySource} 로 datasource URL 과 Kafka bootstrap-servers 를
 * 런타임에 주입하여 실제 인프라와 동일한 환경에서 통합 검증을 수행한다.</p>
 *
 * <p>{@code withReuse(true)} 옵션으로 Docker 컨테이너 재시작 비용을 절감한다.
 * 재사용 기능은 {@code ~/.testcontainers.properties} 에 {@code testcontainers.reuse.enable=true}
 * 를 설정해야 실제로 활성화된다.</p>
 *
 * <p><b>flyway 자동 적용</b>: {@code classpath:db/migration} 의 V001 SQL 이 자동 실행되므로
 * {@code outbox_events}, {@code raids} 등 모든 테이블이 테스트 시작 전 준비된다.</p>
 *
 * <p><b>Spring Cloud 비활성화</b>: {@code spring.cloud.compatibility-verifier.enabled=false} /
 * {@code eureka.client.enabled=false} 를 {@link DynamicPropertySource} 로 주입하여
 * Spring Cloud 버전 호환성 검사와 Eureka 연결 시도를 억제한다.</p>
 *
 * <p><b>SecurityConfig 비활성화</b>: {@code SecurityConfig} 에 {@code @ConditionalOnWebApplication} 을
 * 적용하여 {@code webEnvironment = NONE} 환경에서 {@code HttpSecurity} 빈 의존을 제거한다.</p>
 *
 * <p><b>ShedLock 조건</b>: {@code echoturtle.common.infra.scheduling.enabled} 기본값이 false 이므로
 * {@code LockProvider} 빈 미등록 — {@code PollingOutboxRelay} 의 {@code @SchedulerLock} 이 no-op 으로 동작.
 * 통합 테스트에서는 직접 {@link kr.echoturtle.common.event.PollingOutboxRelay#relay()} 를 호출한다.</p>
 *
 * <p><b>Outbox cleanup</b>: {@link BeforeEach} 에서 {@link OutboxRepository#deleteAll()} 을 실행하여
 * 테스트 간 Outbox 데이터 격리를 보장한다. 서브클래스에서 별도 {@link BeforeEach} 를 추가해도 무방하다.</p>
 *
 * @since 2026-05-11
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@Tag("integration")
@ActiveProfiles("local")
public abstract class EngagementIntegrationTestBase {

    /**
     * 공유 PostgreSQL 16-alpine 컨테이너.
     *
     * <p>engagement 스키마와 engagement_user 계정을 사용하여 V001 Flyway migration 과 정합한다.</p>
     */
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgres:16-alpine"))
            .withDatabaseName("turtle")
            .withUsername("engagement_user")
            .withPassword("local")
            .withReuse(true);

    /**
     * 공유 Apache Kafka 4.1.2 컨테이너.
     */
    @SuppressWarnings("resource")
    static final KafkaContainer KAFKA = new KafkaContainer(
            DockerImageName.parse("apache/kafka:4.1.2"))
            .withReuse(true);

    static {
        POSTGRES.start();
        KAFKA.start();
    }

    @Autowired
    private OutboxRepository outboxRepository;

    /**
     * 각 테스트 실행 전 Outbox 레코드를 모두 삭제한다.
     *
     * <p>테스트 간 Outbox 데이터 오염을 방지하여 이전 테스트의 미발행 이벤트가
     * 후속 테스트의 count/filter 검증에 영향을 주지 않도록 격리한다.</p>
     */
    @BeforeEach
    void cleanupOutboxBase() {
        this.outboxRepository.deleteAll();
    }

    /**
     * Testcontainers 런타임 포트를 Spring 환경에 주입한다.
     *
     * <p>{@link PostgreSQLContainer#getJdbcUrl()} 가 이미 {@code ?loggerLevel=OFF} query string 을
     * 포함하므로 추가 파라미터는 {@code &} 로 이어 붙인다. {@code ?} 를 두 번 쓰면 두 번째 query string 이
     * URL parser 에 의해 무시되어 {@code currentSchema} 가 적용되지 않고 {@code shedlock} / {@code raids}
     * 등 engagement 스키마 테이블이 search_path 에서 누락되어 {@code relation does not exist} 오류가
     * 발생한다.</p>
     *
     * <p>datasource URL 에 {@code currentSchema=engagement&reWriteBatchedInserts=true} 파라미터를
     * 포함하여 V001 Flyway migration 의 스키마와 정합한다.</p>
     *
     * @param registry Spring 동적 프로퍼티 레지스트리
     */
    @DynamicPropertySource
    static void overrideProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                POSTGRES.getJdbcUrl()
                        + "&currentSchema=engagement&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("spring.flyway.schemas", () -> "engagement");
        registry.add("spring.flyway.default-schema", () -> "engagement");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> "engagement");
        // Spring Cloud 버전 호환성 검증 비활성화 (통합 테스트 환경에서만)
        registry.add("spring.cloud.compatibility-verifier.enabled", () -> "false");
        // Eureka 클라이언트 비활성화 (테스트 환경에서 discovery 서버 불필요)
        registry.add("eureka.client.enabled", () -> "false");
        // ShedLock LockProvider 비활성화 — @SchedulerLock 이 no-op 으로 동작하여
        // 테스트가 직접 PollingOutboxRelay#relay() 를 호출할 때 lock 경합 없이 실행된다.
        // (local profile 의 application.yml 은 운영 환경 전제로 true 설정)
        registry.add("echoturtle.common.infra.scheduling.enabled", () -> "false");
        // PollingOutboxRelay 의 @Scheduled 백그라운드 실행을 사실상 정지 (1 시간 주기) —
        // 테스트가 명시적으로 호출하는 manual relay() 와의 race condition 을 제거한다.
        registry.add("echoturtle.event.outbox.fixed-delay", () -> "3600000");
    }
}
