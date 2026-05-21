package kr.echoturtle.mqttbridge.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import kr.echoturtle.common.event.TurtleEventTypes;
import kr.echoturtle.common.event.TurtleTopics;
import kr.echoturtle.common.event.envelope.MqttEnvelope;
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
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            this.sut = new UplinkBridgeService(kafkaTemplate, mapper, fixedClock, validator);
        }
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
        @DisplayName("[Happy] 유효한 TrashDetectionPayload 를 TRASH_DETECTED_V1 토픽에 발행한다")
        void publishesValidPayloadToCorrectTopic() {
            // Given
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", true);
            stubKafkaSuccess();
            MqttEnvelope envelope = buildValidTrashEnvelope("TURTLE-001");

            // When
            sut.publishTrashDetection("TURTLE-001", envelope);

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
        @DisplayName("[Happy] 직렬화된 Kafka payload 에 TrashDetectionPayload snake_case 필드가 포함된다")
        void kafkaPayloadContainsTrashDetectionFields() {
            // Given
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", true);
            stubKafkaSuccess();
            MqttEnvelope envelope = buildValidTrashEnvelope("TURTLE-002");

            // When
            sut.publishTrashDetection("TURTLE-002", envelope);

            // Then
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Message<String>> messageCaptor = ArgumentCaptor.forClass(Message.class);
            verify(kafkaTemplate).send(messageCaptor.capture());
            String json = messageCaptor.getValue().getPayload();
            assertThat(json).contains("\"trash_id\":\"trash_20260517_0001\"");
            assertThat(json).contains("\"class_id\":4");
            assertThat(json).contains("\"class_name\":\"plastic_bottle\"");
            assertThat(json).contains("\"confidence\":0.95");
            assertThat(json).contains("\"status\":\"detected\"");
        }

        @Test
        @DisplayName("[Happy] class_name 이 null 인 payload 도 정상 발행한다")
        void publishesPayloadWithNullClassName() {
            // Given
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", true);
            stubKafkaSuccess();
            MqttEnvelope envelope = buildTrashEnvelopeWithoutClassName("TURTLE-003");

            // When / Then
            assertThatCode(() -> sut.publishTrashDetection("TURTLE-003", envelope))
                    .doesNotThrowAnyException();

            @SuppressWarnings("unchecked")
            ArgumentCaptor<Message<String>> messageCaptor = ArgumentCaptor.forClass(Message.class);
            verify(kafkaTemplate).send(messageCaptor.capture());
            assertThat(messageCaptor.getValue().getHeaders().get(KafkaHeaders.TOPIC))
                    .isEqualTo(TurtleTopics.TRASH_DETECTED_V1);
        }

        @Test
        @DisplayName("[Edge] confidence 경계값 0.0 인 payload 를 정상 발행한다")
        void publishesPayloadWithMinConfidence() {
            // Given
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", true);
            stubKafkaSuccess();
            final Map<String, Object> data = buildBaseDataMap();
            data.put("confidence", 0.0);
            MqttEnvelope envelope = new MqttEnvelope("msg_20260517_000001", "trash_detected",
                    "TURTLE-004", null, null, null,
                    OffsetDateTime.now(), data);

            // When / Then
            assertThatCode(() -> sut.publishTrashDetection("TURTLE-004", envelope))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("[Negative] 발행 flag 비활성화 시 Kafka 호출 없이 반환한다")
        void doesNotPublishWhenFlagDisabled() {
            // Given — flag default: false
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", false);
            MqttEnvelope envelope = buildValidTrashEnvelope("TURTLE-005");

            // When
            sut.publishTrashDetection("TURTLE-005", envelope);

            // Then
            verify(kafkaTemplate, never()).send(any(Message.class));
        }

        @Test
        @DisplayName("[Negative] class_id ↔ class_name 불일치 시 Kafka 발행 없이 warn 로그만 남긴다")
        void doesNotPublishWhenClassNameMismatch() {
            // Given
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", true);
            final Map<String, Object> data = buildBaseDataMap();
            data.put("class_name", "can"); // class_id=4 (plastic_bottle) 와 불일치
            MqttEnvelope envelope = new MqttEnvelope("msg_20260517_000001", "trash_detected",
                    "TURTLE-006", null, null, null,
                    OffsetDateTime.now(), data);

            // When
            sut.publishTrashDetection("TURTLE-006", envelope);

            // Then — Kafka 발행 없음
            verify(kafkaTemplate, never()).send(any(Message.class));
        }

        @Test
        @DisplayName("[Negative] 역직렬화 불가 data (필수 필드 타입 불일치) 시 Kafka 발행 없이 warn 로그만 남긴다")
        void doesNotPublishOnDeserializationFailure() {
            // Given
            ReflectionTestUtils.setField(sut, "trashDetectionKafkaPublishEnabled", true);
            Map<String, Object> malformedData = Map.of(
                    "trash_id", 12345, // Integer, String 이어야 함
                    "class_id", "not-a-number"
            );
            MqttEnvelope envelope = new MqttEnvelope("msg_20260517_000001", "trash_detected",
                    "TURTLE-007", null, null, null,
                    OffsetDateTime.now(), malformedData);

            // When / Then — 예외 전파 없음
            assertThatCode(() -> sut.publishTrashDetection("TURTLE-007", envelope))
                    .doesNotThrowAnyException();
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

            MqttEnvelope envelope = buildValidTrashEnvelope("TURTLE-008");

            // When / Then
            assertThatCode(() -> sut.publishTrashDetection("TURTLE-008", envelope))
                    .doesNotThrowAnyException();
        }

        // ---- 픽스처 헬퍼 ----

        private Map<String, Object> buildBaseDataMap() {
            // mutable map 을 반환하여 테스트별 override 가능
            final Map<String, Object> data = new LinkedHashMap<>();
            data.put("trash_id", "trash_20260517_0001");
            data.put("class_id", 4);
            data.put("class_name", "plastic_bottle");
            data.put("position", Map.of(
                    "frame_id", "map",
                    "x", 1.0, "y", 2.0, "z", 0.0,
                    "unit", "m"
            ));
            data.put("status", "detected");
            data.put("observed_at", "2026-05-17T10:00:00Z");
            data.put("confidence", 0.95);
            return data;
        }

        private MqttEnvelope buildValidTrashEnvelope(final String deviceId) {
            return new MqttEnvelope(
                    "msg_20260517_000001",
                    "trash_detected",
                    deviceId, null, null, null,
                    OffsetDateTime.now(),
                    buildBaseDataMap());
        }

        private MqttEnvelope buildTrashEnvelopeWithoutClassName(final String deviceId) {
            final Map<String, Object> data = buildBaseDataMap();
            data.remove("class_name");
            return new MqttEnvelope(
                    "msg_20260517_000001",
                    "trash_detected",
                    deviceId, null, null, null,
                    OffsetDateTime.now(),
                    data);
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
