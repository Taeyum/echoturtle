package kr.echoturtle.mqttbridge.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.CompletableFuture;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.mqttbridge.domain.MqttBridgeTopics;
import kr.echoturtle.mqttbridge.domain.RobotStatusPayload;
import kr.echoturtle.mqttbridge.domain.RobotTelemetryPayload;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.support.SendResult;
import org.springframework.messaging.Message;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link UplinkBridgeService} 단위 테스트.
 *
 * @since 2026-05-10
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("UplinkBridgeService")
class UplinkBridgeServiceTest {

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private UplinkBridgeService sut;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        Clock fixedClock = Clock.fixed(Instant.parse("2026-05-10T00:00:00Z"), ZoneOffset.UTC);
        this.sut = new UplinkBridgeService(kafkaTemplate, mapper, fixedClock);
    }

    @Nested
    @DisplayName("publishRobotStatus")
    class PublishRobotStatus {

        @Test
        @DisplayName("[Happy] 로봇 상태 페이로드를 ROBOT_STATUS_V1 토픽 + ce_source/ce_type/ce_id header 와 함께 발행한다")
        void publishesToCorrectTopicWithCloudEventHeaders() {
            // Given
            stubKafkaSuccess();
            RobotStatusPayload payload = new RobotStatusPayload(
                    "TURTLE-001", "IDLE", 80, 37.5665, 126.9780,
                    OffsetDateTime.now());

            // When
            sut.publishRobotStatus("TURTLE-001", payload);

            // Then
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Message<String>> messageCaptor = ArgumentCaptor.forClass(Message.class);
            verify(kafkaTemplate).send(messageCaptor.capture());

            Message<String> sent = messageCaptor.getValue();
            assertThat(sent.getHeaders().get(KafkaHeaders.TOPIC))
                    .isEqualTo(TurtleTopics.ROBOT_STATUS_V1);
            assertThat(sent.getHeaders().get(KafkaHeaders.KEY)).isEqualTo("TURTLE-001");
            assertThat(sent.getHeaders().get("ce_source"))
                    .isEqualTo("/turtle/mqtt-bridge-service");
            assertThat(sent.getHeaders().get("ce_type")).isEqualTo("robot.status.reported.v1");
            assertThat(sent.getHeaders().get("ce_id")).isInstanceOf(String.class);
            assertThat(sent.getPayload()).contains("\"source\":\"/turtle/mqtt-bridge-service\"");
            assertThat(sent.getPayload()).contains("robot.status.reported.v1");
        }

        @Test
        @DisplayName("[Edge] 배터리 잔량이 0인 경우에도 페이로드를 정상 발행한다")
        void publishesWithZeroBattery() {
            // Given
            stubKafkaSuccess();
            RobotStatusPayload payload = new RobotStatusPayload(
                    "TURTLE-002", "ERROR", 0, 0.0, 0.0,
                    OffsetDateTime.now());

            // When
            sut.publishRobotStatus("TURTLE-002", payload);

            // Then
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Message<String>> messageCaptor = ArgumentCaptor.forClass(Message.class);
            verify(kafkaTemplate).send(messageCaptor.capture());
            assertThat(messageCaptor.getValue().getHeaders().get(KafkaHeaders.TOPIC))
                    .isEqualTo(TurtleTopics.ROBOT_STATUS_V1);
            assertThat(messageCaptor.getValue().getHeaders().get(KafkaHeaders.KEY))
                    .isEqualTo("TURTLE-002");
        }

        @Test
        @DisplayName("[Negative] Kafka 발행 실패 시 예외가 전파되지 않고 로그만 남긴다")
        void doesNotThrowOnKafkaFailure() {
            // Given
            CompletableFuture<SendResult<String, String>> failedFuture = new CompletableFuture<>();
            failedFuture.completeExceptionally(new RuntimeException("Kafka 연결 실패"));
            when(kafkaTemplate.send(any(Message.class))).thenReturn(failedFuture);

            RobotStatusPayload payload = new RobotStatusPayload(
                    "TURTLE-003", "OFFLINE", 50, 37.0, 127.0,
                    OffsetDateTime.now());

            // When / Then — 예외가 전파되지 않는다
            org.assertj.core.api.Assertions.assertThatCode(
                    () -> sut.publishRobotStatus("TURTLE-003", payload)
            ).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("publishRobotTelemetry")
    class PublishRobotTelemetry {

        @Test
        @DisplayName("[Happy] 로봇 텔레메트리 페이로드를 ROBOT_TELEMETRY_V1 토픽 + ce_type=robot.telemetry.reported.v1 header 와 함께 발행한다")
        void publishesToCorrectTopicWithCloudEventHeaders() {
            // Given
            stubKafkaSuccess();
            RobotTelemetryPayload payload = new RobotTelemetryPayload(
                    "TURTLE-001", Map.of("speed", 1.5, "angle", 45.0),
                    OffsetDateTime.now());

            // When
            sut.publishRobotTelemetry("TURTLE-001", payload);

            // Then
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Message<String>> messageCaptor = ArgumentCaptor.forClass(Message.class);
            verify(kafkaTemplate).send(messageCaptor.capture());
            Message<String> sent = messageCaptor.getValue();
            assertThat(sent.getHeaders().get(KafkaHeaders.TOPIC))
                    .isEqualTo(MqttBridgeTopics.ROBOT_TELEMETRY_V1);
            assertThat(sent.getHeaders().get("ce_type"))
                    .isEqualTo("robot.telemetry.reported.v1");
            assertThat(sent.getHeaders().get("ce_source"))
                    .isEqualTo("/turtle/mqtt-bridge-service");
        }

        @Test
        @DisplayName("[Edge] 빈 metrics 맵인 경우에도 정상 발행한다")
        void publishesWithEmptyMetrics() {
            // Given
            stubKafkaSuccess();
            RobotTelemetryPayload payload = new RobotTelemetryPayload(
                    "TURTLE-001", Map.of(), OffsetDateTime.now());

            // When / Then — 예외가 전파되지 않는다
            org.assertj.core.api.Assertions.assertThatCode(
                    () -> sut.publishRobotTelemetry("TURTLE-001", payload)
            ).doesNotThrowAnyException();
        }
    }

    @SuppressWarnings("unchecked")
    private void stubKafkaSuccess() {
        RecordMetadata metadata = new RecordMetadata(
                new TopicPartition("topic", 0), 0L, 0, 0L, 0, 0);
        SendResult<String, String> sendResult = new SendResult<>(null, metadata);
        when(kafkaTemplate.send(any(Message.class)))
                .thenReturn(CompletableFuture.completedFuture(sendResult));
    }
}
