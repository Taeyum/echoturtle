package kr.echoturtle.mqttbridge.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.mqttbridge.domain.MqttBridgeTopics;
import kr.echoturtle.mqttbridge.domain.RobotStatusPayload;
import kr.echoturtle.mqttbridge.domain.RobotTelemetryPayload;
import kr.echoturtle.mqttbridge.domain.TrashDetectionPayload;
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
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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
            assertThatCode(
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
            assertThatCode(
                    () -> sut.publishRobotTelemetry("TURTLE-001", payload)
            ).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("publishTrashDetection")
    class PublishTrashDetection {

        @Test
        @DisplayName("[Happy] 발행 flag 활성화 시 TRASH_DETECTED_V1 토픽에 ce_source/ce_type/ce_id header 와 함께 발행한다")
        void publishesToCorrectTopicWithCloudEventHeaders() {
            // Given
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", true);
            stubKafkaSuccess();
            TrashDetectionPayload payload = buildTrashPayload("TRASH-001", "TURTLE-001");

            // When
            sut.publishTrashDetection("TURTLE-001", payload);

            // Then
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Message<String>> messageCaptor = ArgumentCaptor.forClass(Message.class);
            verify(kafkaTemplate).send(messageCaptor.capture());

            Message<String> sent = messageCaptor.getValue();
            assertThat(sent.getHeaders().get(KafkaHeaders.TOPIC))
                    .isEqualTo(TurtleTopics.TRASH_DETECTED_V1);
            assertThat(sent.getHeaders().get(KafkaHeaders.KEY)).isEqualTo("TURTLE-001");
            assertThat(sent.getHeaders().get("ce_source"))
                    .isEqualTo("/turtle/mqtt-bridge-service");
            assertThat(sent.getHeaders().get("ce_type"))
                    .isEqualTo(TurtleEventTypes.TRASH_DETECTED_V1);
            assertThat(sent.getHeaders().get("ce_id")).isInstanceOf(String.class);
        }

        @Test
        @DisplayName("[Happy] payload 12 필드가 CloudEventEnvelope data 에 직렬화된다")
        void payloadFieldsAreSerializedIntoEnvelopeData() {
            // Given
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", true);
            stubKafkaSuccess();
            TrashDetectionPayload payload = buildTrashPayload("TRASH-002", "TURTLE-002");

            // When
            sut.publishTrashDetection("TURTLE-002", payload);

            // Then
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Message<String>> messageCaptor = ArgumentCaptor.forClass(Message.class);
            verify(kafkaTemplate).send(messageCaptor.capture());
            String json = messageCaptor.getValue().getPayload();
            assertThat(json).contains("\"trashId\":\"TRASH-002\"");
            assertThat(json).contains("\"deviceId\":\"TURTLE-002\"");
            assertThat(json).contains("\"classId\":1");
            assertThat(json).contains("\"className\":\"plastic_bottle\"");
            assertThat(json).contains("\"detectionStatus\":\"DETECTED\"");
            assertThat(json).contains("\"confidence\":0.95");
        }

        @Test
        @DisplayName("[Edge] raidId 가 null 인 페이로드도 정상 발행한다")
        void publishesWithNullRaidId() {
            // Given
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", true);
            stubKafkaSuccess();
            TrashDetectionPayload payload = new TrashDetectionPayload(
                    "TRASH-003", "TURTLE-003", 2, "can", "TRACKED",
                    OffsetDateTime.now(), null,
                    new TrashDetectionPayload.Position(1.0, 2.0, 0.0),
                    new TrashDetectionPayload.Size(0.1, 0.2, 0.1),
                    0.88, null);

            // When / Then
            assertThatCode(() -> sut.publishTrashDetection("TURTLE-003", payload))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("[Negative] 발행 flag 비활성화 시 Kafka 호출 없이 반환한다")
        void doesNotPublishWhenFlagDisabled() {
            // Given — flag default: false (설정 없으면 false)
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", false);
            TrashDetectionPayload payload = buildTrashPayload("TRASH-004", "TURTLE-004");

            // When
            sut.publishTrashDetection("TURTLE-004", payload);

            // Then
            verify(kafkaTemplate, never()).send(any(Message.class));
        }

        @Test
        @DisplayName("[Negative] Kafka 발행 실패 시 예외가 전파되지 않는다")
        void doesNotThrowOnKafkaFailure() {
            // Given
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", true);
            CompletableFuture<SendResult<String, String>> failedFuture = new CompletableFuture<>();
            failedFuture.completeExceptionally(new RuntimeException("Kafka 연결 실패"));
            when(kafkaTemplate.send(any(Message.class))).thenReturn(failedFuture);

            TrashDetectionPayload payload = buildTrashPayload("TRASH-005", "TURTLE-005");

            // When / Then
            assertThatCode(() -> sut.publishTrashDetection("TURTLE-005", payload))
                    .doesNotThrowAnyException();
        }

        private TrashDetectionPayload buildTrashPayload(final String trashId, final String deviceId) {
            return new TrashDetectionPayload(
                    trashId, deviceId, 1, "plastic_bottle", "DETECTED",
                    OffsetDateTime.now(), UUID.randomUUID(),
                    new TrashDetectionPayload.Position(1.5, 2.3, 0.0),
                    new TrashDetectionPayload.Size(0.15, 0.25, 0.15),
                    0.95, "https://example.com/img.jpg");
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
