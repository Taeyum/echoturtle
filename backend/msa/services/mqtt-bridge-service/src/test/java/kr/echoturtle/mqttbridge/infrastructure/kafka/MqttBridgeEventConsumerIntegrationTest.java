package kr.echoturtle.mqttbridge.infrastructure.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import kr.echoturtle.mqttbridge.domain.DownlinkCommandPort;
import kr.echoturtle.mqttbridge.domain.MqttBridgeTopics;
import kr.echoturtle.mqttbridge.domain.RobotCommandPayload;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.verify;

/**
 * {@link MqttBridgeEventConsumer} Kafka 통합 테스트.
 *
 * <p>EmbeddedKafka 를 사용하여 실제 Kafka 브로커 없이 메시지 consume 흐름을 검증한다.</p>
 *
 * @since 2026-05-10
 */
@SpringBootTest(
        classes = {
                MqttBridgeEventConsumerIntegrationTest.TestConfig.class,
                MqttBridgeEventConsumer.class
        },
        webEnvironment = SpringBootTest.WebEnvironment.NONE
)
@EmbeddedKafka(
        partitions = 1,
        topics = {MqttBridgeTopics.ROBOT_COMMAND_V1}
)
@TestPropertySource(properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.consumer.group-id=mqtt-bridge-test",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.kafka.consumer.key-deserializer=org.apache.kafka.common.serialization.StringDeserializer",
        "spring.kafka.consumer.value-deserializer=org.apache.kafka.common.serialization.StringDeserializer",
        "echoturtle.event.kafka.consumer.enabled=true"
})
@DirtiesContext
@Tag("integration")
@DisplayName("MqttBridgeEventConsumer 통합 테스트 (EmbeddedKafka)")
class MqttBridgeEventConsumerIntegrationTest {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private DownlinkCommandPort downlinkBridgeService;

    @Test
    @DisplayName("[Happy] Kafka 토픽에서 명령 이벤트를 consume 하여 DownlinkBridgeService 에 위임한다")
    void consumesCommandEventAndDelegates() throws Exception {
        // Given
        ObjectMapper mapper = new ObjectMapper();
        RobotCommandPayload command = new RobotCommandPayload("TURTLE-001", "MOVE", Map.of());
        String envelope = mapper.writeValueAsString(Map.of(
                "id", "test-event-id",
                "source", "/turtle/robot-device-service",
                "specversion", "1.0",
                "type", "robot.command.issued.v1",
                "data", command
        ));
        ProducerRecord<String, String> record = new ProducerRecord<>(
                MqttBridgeTopics.ROBOT_COMMAND_V1, "TURTLE-001", envelope);
        record.headers().add("ce_source", "/turtle/robot-device-service".getBytes());

        // When
        kafkaTemplate.send(record).get();

        // Then
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> {
                    ArgumentCaptor<RobotCommandPayload> captor =
                            ArgumentCaptor.forClass(RobotCommandPayload.class);
                    verify(downlinkBridgeService).sendCommandToRobot(captor.capture());
                    assertThat(captor.getValue().robotId()).isEqualTo("TURTLE-001");
                });
    }

    @Configuration
    @Import(KafkaAutoConfiguration.class)
    @EnableKafka
    static class TestConfig {

        @Bean
        public io.micrometer.core.instrument.MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }

        @Bean
        public ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean
        public DownlinkCommandPort downlinkCommandPort() {
            return Mockito.mock(DownlinkCommandPort.class);
        }
    }
}
