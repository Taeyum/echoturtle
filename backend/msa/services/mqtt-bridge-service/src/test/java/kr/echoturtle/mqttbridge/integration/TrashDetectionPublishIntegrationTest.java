package kr.echoturtle.mqttbridge.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.mqttbridge.application.UplinkBridgeService;
import kr.echoturtle.mqttbridge.domain.TrashDetectionPayload;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.KafkaMessageListenerContainer;
import org.springframework.kafka.listener.MessageListener;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link UplinkBridgeService#publishTrashDetection} EmbeddedKafka 통합 테스트.
 *
 * <p>실제 Kafka producer → consumer 흐름을 EmbeddedKafka 로 검증한다.
 * feature flag 활성화 시 {@code turtle.trash.detected.v1} 토픽에 CloudEvents envelope 이
 * 올바르게 발행되는지 end-to-end 로 확인한다.</p>
 *
 * @since 2026-05-17
 */
@SpringBootTest(
        classes = {
                TrashDetectionPublishIntegrationTest.TestConfig.class,
                UplinkBridgeService.class
        },
        webEnvironment = SpringBootTest.WebEnvironment.NONE
)
@EmbeddedKafka(
        partitions = 1,
        topics = {TurtleTopics.TRASH_DETECTED_V1}
)
@TestPropertySource(properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.consumer.group-id=trash-detection-test",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.kafka.consumer.key-deserializer=org.apache.kafka.common.serialization.StringDeserializer",
        "spring.kafka.consumer.value-deserializer=org.apache.kafka.common.serialization.StringDeserializer",
        "spring.kafka.producer.key-serializer=org.apache.kafka.common.serialization.StringSerializer",
        "spring.kafka.producer.value-serializer=org.apache.kafka.common.serialization.StringSerializer",
        "echoturtle.event.kafka.producer.enabled=true",
        "echoturtle.mqtt-bridge.trash-detection.kafka-publish-enabled=true"
})
@DirtiesContext
@Tag("integration")
@DisplayName("TrashDetection Kafka 발행 통합 테스트 (EmbeddedKafka)")
class TrashDetectionPublishIntegrationTest {

    @Autowired
    private UplinkBridgeService uplinkBridgeService;

    @Autowired
    private ConsumerFactory<String, String> consumerFactory;

    private KafkaMessageListenerContainer<String, String> container;
    private BlockingQueue<ConsumerRecord<String, String>> records;

    @BeforeEach
    void setUp() {
        this.records = new LinkedBlockingQueue<>();
        ContainerProperties props = new ContainerProperties(TurtleTopics.TRASH_DETECTED_V1);
        props.setMessageListener((MessageListener<String, String>) this.records::offer);
        this.container = new KafkaMessageListenerContainer<>(this.consumerFactory, props);
        this.container.start();
    }

    @AfterEach
    void tearDown() {
        if (this.container != null) {
            this.container.stop();
        }
    }

    @Test
    @DisplayName("[Happy] publishTrashDetection 호출 시 TRASH_DETECTED_V1 토픽에 CloudEvents envelope 이 발행된다")
    void publishesTrashDetectionToKafkaTopic() throws Exception {
        // Given
        TrashDetectionPayload payload = new TrashDetectionPayload(
                "TRASH-IT-001", "TURTLE-001", 1, "plastic_bottle", "DETECTED",
                OffsetDateTime.now(ZoneOffset.UTC), UUID.randomUUID(),
                new TrashDetectionPayload.Position(1.5, 2.3, 0.0),
                new TrashDetectionPayload.Size(0.15, 0.25, 0.15),
                0.95, "https://example.com/trash.jpg");

        // When
        this.uplinkBridgeService.publishTrashDetection("TURTLE-001", payload);

        // Then
        ConsumerRecord<String, String> received = this.records.poll(10, TimeUnit.SECONDS);
        assertThat(received).isNotNull();
        assertThat(received.key()).isEqualTo("TURTLE-001");
        assertThat(received.value()).contains("\"type\":\"" + TurtleEventTypes.TRASH_DETECTED_V1 + "\"");
        assertThat(received.value()).contains("\"source\":\"/turtle/mqtt-bridge-service\"");
        assertThat(received.value()).contains("\"trashId\":\"TRASH-IT-001\"");
        assertThat(received.value()).contains("\"deviceId\":\"TURTLE-001\"");

        // CloudEvents header 검증
        var ceTypeHeader = received.headers().lastHeader("ce_type");
        assertThat(ceTypeHeader).isNotNull();
        assertThat(new String(ceTypeHeader.value())).isEqualTo(TurtleEventTypes.TRASH_DETECTED_V1);
    }

    @Test
    @DisplayName("[Negative] feature flag 비활성화 시 토픽에 메시지가 발행되지 않는다")
    void doesNotPublishWhenFlagDisabled() throws Exception {
        // Given
        ReflectionTestUtils.setField(this.uplinkBridgeService, "trashDetectionKafkaPublishEnabled", false);
        TrashDetectionPayload payload = new TrashDetectionPayload(
                "TRASH-IT-002", "TURTLE-002", 2, "can", "TRACKED",
                OffsetDateTime.now(ZoneOffset.UTC), null,
                new TrashDetectionPayload.Position(0.5, 1.0, 0.0),
                new TrashDetectionPayload.Size(0.08, 0.12, 0.08),
                0.88, null);

        // When
        this.uplinkBridgeService.publishTrashDetection("TURTLE-002", payload);

        // Then — 메시지가 발행되지 않으므로 timeout 후 null 반환
        ConsumerRecord<String, String> received = this.records.poll(2, TimeUnit.SECONDS);
        assertThat(received).isNull();
    }

    /**
     * EmbeddedKafka 통합 테스트용 최소 Spring Context 설정.
     */
    @Configuration
    @Import(KafkaAutoConfiguration.class)
    @EnableKafka
    static class TestConfig {

        @Bean
        public ObjectMapper objectMapper() {
            ObjectMapper mapper = new ObjectMapper();
            mapper.registerModule(new JavaTimeModule());
            return mapper;
        }

        @Bean
        public Clock clock() {
            return Clock.systemUTC();
        }
    }
}
