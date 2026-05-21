package kr.echoturtle.mqttbridge.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.common.event.envelope.MqttEnvelope;
import kr.echoturtle.mqttbridge.application.UplinkBridgeService;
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
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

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
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ConsumerFactory<String, String> consumerFactory;

    private KafkaMessageListenerContainer<String, String> container;
    private BlockingQueue<ConsumerRecord<String, String>> records;

    @BeforeEach
    void setUp() throws Exception {
        // producer lazy-init 을 강제 완료 — KafkaTemplate 은 첫 send() 호출 전까지 Kafka producer 를
        // 초기화하지 않는다. enable.idempotence=true 환경에서는 ProducerId 획득에 추가 시간이 소요되므로,
        // consumer waitForAssignment 이전에 flush() 로 producer 를 미리 warm-up 한다.
        // 이렇게 하지 않으면 첫 send() 와 flush() 사이에 producer 초기화가 겹쳐 메시지가 consumer 에
        // 도달하기 전에 poll() timeout 이 만료될 수 있다.
        this.kafkaTemplate.flush();
        this.records = new LinkedBlockingQueue<>();
        ContainerProperties props = new ContainerProperties(TurtleTopics.TRASH_DETECTED_V1);
        props.setMessageListener((MessageListener<String, String>) this.records::offer);
        this.container = new KafkaMessageListenerContainer<>(this.consumerFactory, props);
        this.container.start();
        // consumer 가 파티션 assignment 를 완료할 때까지 대기 — 발행 전 consumer 가 준비되지 않으면
        // earliest offset 재설정 전에 메시지가 발행되어 수신 불가 발생
        ContainerTestUtils.waitForAssignment(this.container, 1);
    }

    @AfterEach
    void tearDown() {
        if (this.container != null) {
            this.container.stop();
        }
        // Negative 테스트가 flag 를 false 로 변경했을 때 다음 테스트에서 기본값으로 복원한다.
        // @DirtiesContext 기본 classMode = AFTER_CLASS 이므로 같은 context 를 공유하는 두 테스트 간
        // ReflectionTestUtils.setField 부작용이 전파되는 것을 방지한다.
        ReflectionTestUtils.setField(this.uplinkBridgeService, "trashDetectionKafkaPublishEnabled", true);
    }

    @Test
    @DisplayName("[Happy] publishTrashDetection 호출 시 TRASH_DETECTED_V1 토픽에 CloudEvents envelope 이 발행된다")
    void publishesTrashDetectionToKafkaTopic() throws Exception {
        // Given — TrashDetectionPayload 의 @NotNull/@NotBlank 필드를 모두 충족하는 payload.
        // Map 의 "position" 은 Jackson convertValue 로 PositionPayload 에 바인딩되고,
        // "observed_at" 은 OffsetDateTime 객체를 직접 전달해야 JavaTimeModule 이 직렬화·역직렬화한다
        // (String → OffsetDateTime 바인딩은 JavaTimeModule 구성 방식에 따라 실패 가능).
        MqttEnvelope envelope = new MqttEnvelope(
                "msg_20260517_000001",
                "trash_detected",
                "TURTLE-001", null, null, null,
                OffsetDateTime.now(ZoneOffset.UTC),
                Map.of(
                        "trash_id", "TRASH-IT-001",
                        "class_id", 4,
                        "class_name", "plastic_bottle",
                        "position", Map.of(
                                "frame_id", "map",
                                "x", 1.0,
                                "y", 2.0,
                                "z", 0.0,
                                "unit", "m"
                        ),
                        "status", "detected",
                        "observed_at", OffsetDateTime.now(ZoneOffset.UTC),
                        "confidence", 0.95
                ));

        // When
        this.uplinkBridgeService.publishTrashDetection("TURTLE-001", envelope);
        // KafkaTemplate.send() 는 비동기이므로 flush 로 producer 버퍼를 즉시 전송한다
        this.kafkaTemplate.flush();

        // Then
        ConsumerRecord<String, String> received = this.records.poll(10, TimeUnit.SECONDS);
        assertThat(received).isNotNull();
        assertThat(received.key()).isEqualTo("TURTLE-001");
        assertThat(received.value()).contains("\"type\":\"" + TurtleEventTypes.TRASH_DETECTED_V1 + "\"");
        assertThat(received.value()).contains("\"source\":\"/turtle/mqtt-bridge-service\"");
        assertThat(received.value()).contains("trash_id");
        assertThat(received.value()).contains("TRASH-IT-001");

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
        MqttEnvelope envelope = new MqttEnvelope(
                "msg_20260517_000002",
                "trash_detected",
                "TURTLE-002", null, null, null,
                OffsetDateTime.now(ZoneOffset.UTC),
                Map.of(
                        "trash_id", "TRASH-IT-002",
                        "class_id", 5,
                        "position", Map.of(
                                "frame_id", "map",
                                "x", 0.5,
                                "y", 1.5,
                                "z", 0.0,
                                "unit", "m"
                        ),
                        "status", "detected",
                        "observed_at", OffsetDateTime.now(ZoneOffset.UTC),
                        "confidence", 0.88
                ));

        // When
        this.uplinkBridgeService.publishTrashDetection("TURTLE-002", envelope);

        // Then — 메시지가 발행되지 않으므로 timeout 후 null 반환
        ConsumerRecord<String, String> received = this.records.poll(2, TimeUnit.SECONDS);
        assertThat(received).isNull();
    }

    /**
     * EmbeddedKafka 통합 테스트용 최소 Spring Context 설정.
     *
     * <p>{@link UplinkBridgeService} 가 {@code jakarta.validation.Validator} 를 필수 의존성으로 선언하므로,
     * Spring Boot auto-configuration 없이 최소 context 를 구성할 때는
     * {@link LocalValidatorFactoryBean} 을 명시적으로 등록해야 한다.</p>
     */
    @Configuration
    @Import(KafkaAutoConfiguration.class)
    @EnableKafka
    static class TestConfig {

        @Bean
        public ObjectMapper objectMapper() {
            ObjectMapper mapper = new ObjectMapper();
            mapper.registerModule(new JavaTimeModule());
            // OffsetDateTime 을 배열(timestamp) 이 아닌 ISO-8601 문자열로 직렬화.
            // convertValue(Map, TrashDetectionPayload) 에서 Map 의 OffsetDateTime value 를
            // 직렬화 후 역직렬화할 때 배열 형식이면 record 바인딩에 실패하므로 비활성화한다.
            mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
            return mapper;
        }

        @Bean
        public Clock clock() {
            return Clock.systemUTC();
        }

        /**
         * UplinkBridgeService 가 요구하는 {@code jakarta.validation.Validator} bean 을 제공한다.
         *
         * <p>Spring Boot ValidationAutoConfiguration 없이 최소 context 를 구성하므로
         * {@link LocalValidatorFactoryBean} 을 직접 등록한다.</p>
         *
         * @return Hibernate Validator 기반 {@code Validator} 인스턴스
         */
        @Bean
        public LocalValidatorFactoryBean validator() {
            return new LocalValidatorFactoryBean();
        }
    }
}
