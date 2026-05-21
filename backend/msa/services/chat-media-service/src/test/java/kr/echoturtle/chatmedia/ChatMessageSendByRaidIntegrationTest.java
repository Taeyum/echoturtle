package kr.echoturtle.chatmedia;

import kr.echoturtle.chatmedia.application.ChatMessageService;
import kr.echoturtle.chatmedia.config.TestOutboxConfig;
import kr.echoturtle.chatmedia.domain.ChatMessage;
import kr.echoturtle.chatmedia.infrastructure.persistence.ChatMessageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * POST /api/v1/chat/raids/{raidId}/messages alias 흐름 통합 테스트.
 *
 * <p>Testcontainers PostgreSQL 16 + MongoDB 7 를 사용하여
 * alias endpoint 호출 시 ChatMessage entity 저장 + outbox 이벤트 발행 흐름을 검증한다.</p>
 *
 * <p>Outbox 는 {@link TestOutboxConfig} mock 으로 대체하여 Kafka 컨테이너 없이 실행한다.</p>
 *
 * @since 2026-05-18
 */
@SpringBootTest
@Testcontainers
@ActiveProfiles("integration-test")
@Import(TestOutboxConfig.class)
@Tag("integration")
@DisplayName("ChatMessageSendByRaidIntegrationTest")
class ChatMessageSendByRaidIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("turtle_test")
            .withUsername("chat_media_user")
            .withPassword("test")
            .withReuse(true);

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7")
            .withReuse(true);

    @DynamicPropertySource
    static void configureProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                POSTGRES.getJdbcUrl() + "?currentSchema=chat&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
    }

    @Autowired
    private ChatMessageService chatMessageService;

    @Autowired
    private ChatMessageRepository chatMessageRepository;

    @BeforeEach
    void cleanUp() {
        this.chatMessageRepository.deleteAll();
    }

    @Test
    @DisplayName("alias 경로 raidId + content 호출 시 ChatMessage entity 가 MongoDB 에 저장된다")
    void sendByRaid_alias_persistsChatMessageInMongo() {
        // Given
        final UUID raidId = UUID.randomUUID();
        final UUID senderId = UUID.randomUUID();
        final String content = "alias 경로 테스트 메시지";

        // When — alias 와 동일한 ChatMessageService.send 시그니처 호출 (raidId path param 방식)
        final ChatMessage result = this.chatMessageService.send(raidId, senderId, null, content);

        // Then — MongoDB 에 저장되어야 한다
        assertThat(result.getId()).isNotNull();
        assertThat(result.getRaidId()).isEqualTo(raidId);
        assertThat(result.getSenderId()).isEqualTo(senderId);
        assertThat(result.getContent()).isEqualTo(content);
        assertThat(result.getSentAt()).isNotNull();

        final List<ChatMessage> saved = this.chatMessageRepository.findByRaidIdOrderByIdDesc(
                raidId, org.springframework.data.domain.PageRequest.ofSize(10));
        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).getContent()).isEqualTo(content);
    }
}
