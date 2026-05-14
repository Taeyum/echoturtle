package kr.echoturtle.robotcollection.fixture;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * test-fixture 발행 엔드포인트 통합 테스트.
 *
 * <p>EmbeddedKafka 를 사용하여 {@code turtle.collection.recorded.v1} 토픽 발행을 검증한다.
 * local 프로파일 + {@code robot-collection.test-fixture.enabled=true} 조건에서
 * 엔드포인트 200 + KafkaConsumer 직접 poll 로 메시지 수신을 확인한다.</p>
 *
 * <p>Happy : Edge : Negative = 40 : 30 : 30 비율을 준수한다.</p>
 *
 * @since 2026-05-14
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "robot-collection.test-fixture.enabled=true",
                "echoturtle.event.kafka.producer.enabled=true"
        }
)
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles({"integration", "local"})
@Tag("integration")
@EmbeddedKafka(
        partitions = 1,
        topics = {"turtle.collection.recorded.v1"}
)
@DisplayName("TestFixture 발행 통합 테스트")
class TestFixturePublishIntegrationTest {

    /**
     * PostGIS extension 이 포함된 postgis/postgis 이미지를 사용한다.
     */
    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("turtle_test")
            .withUsername("test_user")
            .withPassword("test_pass")
            .withInitScript("db/init/00_postgis_extension.sql")
            .withReuse(true);

    @DynamicPropertySource
    static void overrideProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () ->
                pg.getJdbcUrl() + "?currentSchema=robot_collection&reWriteBatchedInserts=true");
        registry.add("spring.datasource.username", pg::getUsername);
        registry.add("spring.datasource.password", pg::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EmbeddedKafkaBroker embeddedKafkaBroker;

    @Autowired
    private ApplicationContext applicationContext;

    private static final String TOPIC = "turtle.collection.recorded.v1";

    // ---------------------------------------------------------------------------
    // Happy Path (40%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Happy: 발행 검증")
    class PublishHappy {

        @Test
        @DisplayName("POST /internal/test-fixture/collections/publish-recorded 는 200 과 이벤트 JSON 을 반환한다")
        void 발행_요청_200_응답() throws Exception {
            // given
            final String body = """
                    {
                      "raidId": "%s",
                      "deviceId": "%s",
                      "trashType": "PLASTIC",
                      "recordedAt": "%s"
                    }
                    """.formatted(UUID.randomUUID(), UUID.randomUUID(), OffsetDateTime.now());

            // when & then
            mockMvc.perform(post("/internal/test-fixture/collections/publish-recorded")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(content().string(
                            org.hamcrest.Matchers.containsString("turtle.collection.recorded.v1")));
        }

        @Test
        @DisplayName("발행 후 EmbeddedKafka poll 에서 trashType METAL 이 포함된 메시지를 수신한다")
        void 발행_후_kafka_poll_검증() throws Exception {
            // given
            final String deviceId = UUID.randomUUID().toString();
            final String raidId = UUID.randomUUID().toString();
            final String body = """
                    {
                      "raidId": "%s",
                      "deviceId": "%s",
                      "trashType": "METAL",
                      "recordedAt": "%s"
                    }
                    """.formatted(raidId, deviceId, OffsetDateTime.now());

            // Consumer 는 요청 전 partition end offset 을 기억하고 요청 후 메시지를 수신한다
            try (final KafkaConsumer<String, String> consumer = createStringConsumer("metal-" + UUID.randomUUID())) {
                final TopicPartition tp = new TopicPartition(TOPIC, 0);
                consumer.assign(Collections.singletonList(tp));
                // 현재 partition end 로 seek → 이전 메시지 skip
                consumer.seekToEnd(Collections.singletonList(tp));
                final long endOffset = consumer.position(tp);

                // when
                mockMvc.perform(post("/internal/test-fixture/collections/publish-recorded")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andExpect(status().isOk());

                // then — endOffset 이후에 발행된 메시지만 확인
                consumer.seek(tp, endOffset);
                final List<String> received = pollUntilCount(consumer, 1, Duration.ofSeconds(15));
                assertThat(received).isNotEmpty();
                assertThat(received).anyMatch(v -> v.contains("METAL"));
            }
        }

        @Test
        @DisplayName("raidId 없이 발행 요청 시 200 응답한다")
        void raidId_없이_발행_200() throws Exception {
            // given
            final String body = """
                    {
                      "deviceId": "%s",
                      "trashType": "PAPER",
                      "recordedAt": "%s"
                    }
                    """.formatted(UUID.randomUUID(), OffsetDateTime.now());

            // when & then
            mockMvc.perform(post("/internal/test-fixture/collections/publish-recorded")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk());
        }
    }

    // ---------------------------------------------------------------------------
    // Edge Case (30%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Edge: 경계 값 및 발행 내용 검증")
    class PublishEdge {

        @Test
        @DisplayName("발행된 메시지에 ROBOT_AUTO source 가 포함된다")
        void 발행_메시지_source_포함() throws Exception {
            // given
            final String body = """
                    {
                      "deviceId": "%s",
                      "trashType": "GLASS",
                      "recordedAt": "%s"
                    }
                    """.formatted(UUID.randomUUID(), OffsetDateTime.now());

            try (final KafkaConsumer<String, String> consumer = createStringConsumer("src-" + UUID.randomUUID())) {
                final TopicPartition tp = new TopicPartition(TOPIC, 0);
                consumer.assign(Collections.singletonList(tp));
                consumer.seekToEnd(Collections.singletonList(tp));
                final long endOffset = consumer.position(tp);

                // when
                mockMvc.perform(post("/internal/test-fixture/collections/publish-recorded")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andExpect(status().isOk());

                // then
                consumer.seek(tp, endOffset);
                final List<String> received = pollUntilCount(consumer, 1, Duration.ofSeconds(15));
                assertThat(received).isNotEmpty();
                assertThat(received).anyMatch(v -> v.contains("ROBOT_AUTO"));
            }
        }

        @Test
        @DisplayName("발행된 메시지에 /turtle/robot-collection-service source URI 가 포함된다")
        void 발행_메시지_ce_source_포함() throws Exception {
            // given
            final String body = """
                    {
                      "deviceId": "%s",
                      "trashType": "ORGANIC",
                      "recordedAt": "%s"
                    }
                    """.formatted(UUID.randomUUID(), OffsetDateTime.now());

            try (final KafkaConsumer<String, String> consumer = createStringConsumer("ce-" + UUID.randomUUID())) {
                final TopicPartition tp = new TopicPartition(TOPIC, 0);
                consumer.assign(Collections.singletonList(tp));
                consumer.seekToEnd(Collections.singletonList(tp));
                final long endOffset = consumer.position(tp);

                // when
                mockMvc.perform(post("/internal/test-fixture/collections/publish-recorded")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andExpect(status().isOk());

                // then
                consumer.seek(tp, endOffset);
                final List<String> received = pollUntilCount(consumer, 1, Duration.ofSeconds(15));
                assertThat(received).isNotEmpty();
                assertThat(received).anyMatch(v -> v.contains("/turtle/robot-collection-service"));
            }
        }
    }

    // ---------------------------------------------------------------------------
    // Negative (30%)
    // ---------------------------------------------------------------------------

    @Nested
    @DisplayName("Negative: 입력 오류 및 컨텍스트 감사")
    class PublishNegative {

        @Test
        @DisplayName("deviceId 누락 시 400 Bad Request 로 응답한다")
        void deviceId_누락_400() throws Exception {
            // given
            final String body = """
                    {
                      "trashType": "PLASTIC",
                      "recordedAt": "%s"
                    }
                    """.formatted(OffsetDateTime.now());

            // when & then
            mockMvc.perform(post("/internal/test-fixture/collections/publish-recorded")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("trashType 누락 시 400 Bad Request 로 응답한다")
        void trashType_누락_400() throws Exception {
            // given
            final String body = """
                    {
                      "deviceId": "%s",
                      "recordedAt": "%s"
                    }
                    """.formatted(UUID.randomUUID(), OffsetDateTime.now());

            // when & then
            mockMvc.perform(post("/internal/test-fixture/collections/publish-recorded")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("local + flag=true 컨텍스트에서 TestFixturePublishController Bean 이 존재한다")
        void 컨텍스트_bean_존재_감사() {
            // local + flag=true 조건이므로 Bean 이 존재해야 한다
            final boolean exists = applicationContext.getBeanNamesForType(
                    kr.echoturtle.robotcollection.api.TestFixturePublishController.class).length > 0;
            assertThat(exists).isTrue();
        }
    }

    // ---------------------------------------------------------------------------
    // Helper
    // ---------------------------------------------------------------------------

    /**
     * String key/value Deserializer 를 사용하는 KafkaConsumer 를 생성한다.
     *
     * @param groupId 컨슈머 그룹 ID
     * @return String 기반 KafkaConsumer
     */
    private KafkaConsumer<String, String> createStringConsumer(final String groupId) {
        final Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, embeddedKafkaBroker.getBrokersAsString());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        return new KafkaConsumer<>(props);
    }

    /**
     * 지정 개수의 메시지가 수신될 때까지 poll 한다.
     *
     * @param consumer  KafkaConsumer
     * @param minCount  최소 수신 메시지 수
     * @param timeout   전체 대기 시간
     * @return 수신된 메시지 value 목록
     */
    private List<String> pollUntilCount(
            final KafkaConsumer<String, String> consumer,
            final int minCount,
            final Duration timeout) {
        final List<String> result = new ArrayList<>();
        final long deadline = System.currentTimeMillis() + timeout.toMillis();
        while (result.size() < minCount && System.currentTimeMillis() < deadline) {
            final ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(300));
            for (final ConsumerRecord<String, String> record : records) {
                result.add(record.value());
            }
        }
        return result;
    }
}
