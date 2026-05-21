package kr.echoturtle.robotcollection.bootstrap;

import kr.echoturtle.common.event.OutboxRepository;
import kr.echoturtle.robotcollection.infrastructure.persistence.CollectionEventRepository;
import kr.echoturtle.robotcollection.infrastructure.persistence.HeatmapTileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * robot-collection-service 부팅 회귀 방지 테스트.
 *
 * <p>{@code echoturtle.event.outbox.enabled=true} 환경 (local / prod 프로파일) 에서
 * {@link kr.echoturtle.common.event.CommonEventOutboxAutoConfiguration} 의
 * {@code @EnableJpaRepositories(basePackageClasses = OutboxRepository.class)} 가 활성화되어
 * Spring Data JPA 스캔 범위가 {@code common.event} 패키지로 축소되는 상황을 재현한다.
 * 이 조건에서 서비스 소유 repository
 * ({@link CollectionEventRepository}, {@link HeatmapTileRepository}) 가 빈으로 등록되어야 함을
 * 검증한다.</p>
 *
 * <p>회귀 방지 대상: {@code JpaScanConfig} 가 누락되거나 서비스 패키지 scan 범위에서 제외되면
 * 부팅이 {@code NoSuchBeanDefinitionException: CollectionEventRepository} 로 실패한다.</p>
 *
 * @since 2026-05-14
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@ActiveProfiles("bootstrap")
@Tag("integration")
@DisplayName("robot-collection 부팅 회귀 — outbox 활성 환경")
class BootstrapWithOutboxEnabledTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("turtle_test")
            .withUsername("test_user")
            .withPassword("test_pass")
            .withInitScript("db/init/00_postgis_extension.sql")
            .withReuse(true);

    @SuppressWarnings("resource")
    static final KafkaContainer KAFKA = new KafkaContainer(
            DockerImageName.parse("apache/kafka:4.1.2"))
            .withReuse(true);

    static {
        POSTGRES.start();
        KAFKA.start();
    }

    @DynamicPropertySource
    static void overrideProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                POSTGRES.getJdbcUrl() + "?currentSchema=robot_collection&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @Autowired
    private CollectionEventRepository collectionEventRepository;

    @Autowired
    private HeatmapTileRepository heatmapTileRepository;

    @Autowired
    private OutboxRepository outboxRepository;

    @Test
    @DisplayName("outbox 활성 시에도 서비스 JPA 리포지토리 및 outbox 리포지토리가 모두 빈으로 등록된다")
    void 서비스_JPA_리포지토리와_outbox_리포지토리가_공존한다() {
        assertThat(this.collectionEventRepository)
                .as("CollectionEventRepository 는 JpaScanConfig 에 의해 등록되어야 한다")
                .isNotNull();
        assertThat(this.heatmapTileRepository)
                .as("HeatmapTileRepository 는 JpaScanConfig 에 의해 등록되어야 한다")
                .isNotNull();
        assertThat(this.outboxRepository)
                .as("OutboxRepository 는 CommonEventOutboxAutoConfiguration 에 의해 등록되어야 한다")
                .isNotNull();
    }
}
