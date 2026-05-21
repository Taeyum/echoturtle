package kr.echoturtle.chatmedia.bootstrap;

import kr.echoturtle.chatmedia.infrastructure.persistence.ChatMessageRepository;
import kr.echoturtle.chatmedia.infrastructure.persistence.PhotoRepository;
import kr.echoturtle.chatmedia.infrastructure.persistence.ProcessedEventRepository;
import kr.echoturtle.chatmedia.infrastructure.persistence.TrashPhotoRepository;
import kr.echoturtle.common.event.OutboxRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * chat-media-service 부팅 회귀 방지 테스트.
 *
 * <p>{@code echoturtle.event.outbox.enabled=true} 와 {@code echoturtle.common.infra.mongo.ensure-index=true}
 * 가 동시에 활성화된 환경 (local / prod 프로파일) 에서 context refresh 가 성공해야 함을 검증한다.</p>
 *
 * <p>회귀 방지 대상:
 * <ol>
 *   <li>{@code application.yml} 로컬 Mongo URI 가 잘못된 포트 (예: 27017) 로 fallback 되어
 *       인증이 적용된 monolith Mongo 인스턴스에 연결되면
 *       {@link kr.echoturtle.common.infra.MongoIndexInitializer} 가
 *       {@code MongoCommandException: Unauthorized} 로 부팅 실패한다. 본 테스트는
 *       Testcontainers Mongo URI 로 override 하여 fallback 회귀 시점에 빠르게 감지되지 않으므로,
 *       대신 {@link MongoTemplate} 빈이 정상 주입되고 인덱스 보장이 예외 없이 완료되는지 검증한다.</li>
 *   <li>{@link kr.echoturtle.common.event.CommonEventOutboxAutoConfiguration} 의
 *       {@code @EnableJpaRepositories} 가 활성화된 환경에서도 chat-media 의 JPA repository
 *       ({@link ProcessedEventRepository}) 와 Mongo repository
 *       ({@link ChatMessageRepository}, {@link PhotoRepository}, {@link TrashPhotoRepository}) 가
 *       모두 빈으로 등록되어야 한다.</li>
 * </ol>
 * </p>
 *
 * @since 2026-05-14
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@ActiveProfiles("bootstrap")
@Tag("integration")
@DisplayName("chat-media 부팅 회귀 — outbox + Mongo 동시 활성")
class BootstrapWithOutboxEnabledTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("turtle_test")
            .withUsername("chat_media_user")
            .withPassword("test")
            .withReuse(true);

    @SuppressWarnings("resource")
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7")
            .withReuse(true);

    @SuppressWarnings("resource")
    static final KafkaContainer KAFKA = new KafkaContainer(
            DockerImageName.parse("apache/kafka:4.1.2"))
            .withReuse(true);

    static {
        POSTGRES.start();
        MONGO.start();
        KAFKA.start();
    }

    @DynamicPropertySource
    static void overrideProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                POSTGRES.getJdbcUrl() + "?currentSchema=chat&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private ChatMessageRepository chatMessageRepository;

    @Autowired
    private PhotoRepository photoRepository;

    @Autowired
    private TrashPhotoRepository trashPhotoRepository;

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    @DisplayName("outbox + Mongo 활성 시 JPA·Mongo 리포지토리와 outbox 리포지토리가 공존한다")
    void 모든_리포지토리와_MongoTemplate_이_등록된다() {
        assertThat(this.processedEventRepository)
                .as("ProcessedEventRepository 는 JpaScanConfig 에 의해 등록되어야 한다")
                .isNotNull();
        assertThat(this.chatMessageRepository)
                .as("ChatMessageRepository 는 Mongo 스캔에 의해 등록되어야 한다")
                .isNotNull();
        assertThat(this.photoRepository)
                .as("PhotoRepository 는 Mongo 스캔에 의해 등록되어야 한다")
                .isNotNull();
        assertThat(this.trashPhotoRepository)
                .as("TrashPhotoRepository 는 Mongo 스캔에 의해 등록되어야 한다")
                .isNotNull();
        assertThat(this.outboxRepository)
                .as("OutboxRepository 는 CommonEventOutboxAutoConfiguration 에 의해 등록되어야 한다")
                .isNotNull();
        assertThat(this.mongoTemplate)
                .as("MongoTemplate 은 인덱스 초기화 실행 후 정상 주입되어야 한다")
                .isNotNull();
    }
}
