package kr.echoturtle.mqttbridge.infrastructure.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.OffsetDateTime;
import java.util.Map;
import kr.echoturtle.common.event.envelope.MqttEnvelope;
import kr.echoturtle.mqttbridge.domain.UplinkEventPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.support.MessageBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link MqttUplinkMessageHandler} 단위 테스트.
 *
 * @since 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("MqttUplinkMessageHandler")
class MqttUplinkMessageHandlerTest {

    @Mock
    private UplinkEventPort uplinkEventPort;

    private MqttUplinkMessageHandler sut;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        this.sut = new MqttUplinkMessageHandler(uplinkEventPort, objectMapper, new MqttTopicParser());
    }

    /**
     * 테스트용 MqttEnvelope JSON 문자열을 생성한다.
     */
    private String buildEnvelopeJson(final String type, final Map<String, Object> data) throws Exception {
        MqttEnvelope envelope = new MqttEnvelope(
                "msg_20260517_000001",
                type,
                null, null, null, null,
                OffsetDateTime.parse("2026-05-17T10:00:00+09:00"),
                data
        );
        return this.objectMapper.writeValueAsString(envelope);
    }

    @Nested
    @DisplayName("[Happy] trash_detected 분기")
    class TrashDetected {

        @Test
        @DisplayName("eco-turtle/robots/{id}/events + type=trash_detected 메시지를 올바른 deviceId 로 라우팅한다")
        void routesTrashDetectedToCorrectDeviceId() throws Exception {
            // Given
            String json = buildEnvelopeJson("trash_detected",
                    Map.of("x", 1.0, "y", 2.0, "class_name", "plastic_bottle"));
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "eco-turtle/robots/TURTLE-001/events")
                    .build();

            // When
            sut.handleMessage(message);

            // Then
            ArgumentCaptor<String> deviceIdCaptor = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<MqttEnvelope> envelopeCaptor = ArgumentCaptor.forClass(MqttEnvelope.class);
            verify(uplinkEventPort).publishTrashDetection(deviceIdCaptor.capture(), envelopeCaptor.capture());
            assertThat(deviceIdCaptor.getValue()).isEqualTo("TURTLE-001");
            assertThat(envelopeCaptor.getValue().type()).isEqualTo("trash_detected");
        }

        @Test
        @DisplayName("trash_detected 수신 시 publishRobotStatus/publishRobotTelemetry 는 호출되지 않는다")
        void doesNotCallOtherPortMethods() throws Exception {
            // Given
            String json = buildEnvelopeJson("trash_detected", Map.of());
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "eco-turtle/robots/TURTLE-002/events")
                    .build();

            // When
            sut.handleMessage(message);

            // Then
            verify(uplinkEventPort, never()).publishRobotStatus(any(), any());
            verify(uplinkEventPort, never()).publishRobotTelemetry(any(), any());
        }
    }

    @Nested
    @DisplayName("[Happy] robot_status 분기")
    class RobotStatus {

        @Test
        @DisplayName("type=robot_status 메시지는 publishTrashDetection 을 호출하지 않고 로그만 남긴다")
        void doesNotPublishForRobotStatus() throws Exception {
            // Given
            String json = buildEnvelopeJson("robot_status", Map.of("battery", 80));
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "eco-turtle/robots/TURTLE-003/status")
                    .build();

            // When
            sut.handleMessage(message);

            // Then — 후속 Story 전까지 publishTrashDetection 미호출
            verify(uplinkEventPort, never()).publishTrashDetection(any(), any());
        }
    }

    @Nested
    @DisplayName("[Edge] 알 수 없는 type + 처리 예정 type")
    class UnhandledTypes {

        @Test
        @DisplayName("bin_status type 은 예외 없이 로그만 남긴다")
        void handlesBinStatusWithoutException() throws Exception {
            // Given
            String json = buildEnvelopeJson("bin_status", Map.of("fill_level", 50));
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "eco-turtle/bins/bin_001/status")
                    .build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
            verify(uplinkEventPort, never()).publishTrashDetection(any(), any());
        }

        @Test
        @DisplayName("error_report type 은 예외 없이 로그만 남긴다")
        void handlesErrorReportWithoutException() throws Exception {
            // Given
            String json = buildEnvelopeJson("error_report", Map.of("code", "E001"));
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "eco-turtle/robots/TURTLE-004/errors")
                    .build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("완전히 미지원 type 은 예외 없이 warn 로그만 남긴다")
        void handlesCompletelyUnknownTypeWithoutException() throws Exception {
            // Given
            String json = buildEnvelopeJson("totally_unknown_type", Map.of());
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "eco-turtle/robots/TURTLE-005/events")
                    .build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("[Negative] 토픽 파싱 실패")
    class TopicParseFailures {

        @Test
        @DisplayName("토픽 헤더가 없는 메시지는 예외 없이 무시한다")
        void ignoresMessageWithoutTopicHeader() {
            // Given
            var message = MessageBuilder.withPayload("{}").build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
            verify(uplinkEventPort, never()).publishTrashDetection(any(), any());
        }

        @Test
        @DisplayName("3-tier 토픽(robot/+/trash)은 파싱 실패 후 예외 없이 무시한다")
        void ignoresOldStyleThreeTierTopic() throws Exception {
            // Given
            String json = buildEnvelopeJson("trash_detected", Map.of());
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "robot/TURTLE-001/trash")
                    .build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
            verify(uplinkEventPort, never()).publishTrashDetection(any(), any());
        }

        @Test
        @DisplayName("미지원 device_type 토픽은 예외 없이 무시한다")
        void ignoresUnknownDeviceType() throws Exception {
            // Given
            String json = buildEnvelopeJson("trash_detected", Map.of());
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "eco-turtle/sensors/sensor_001/events")
                    .build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
            verify(uplinkEventPort, never()).publishTrashDetection(any(), any());
        }

        @Test
        @DisplayName("유효하지 않은 JSON 페이로드는 예외 없이 로그만 남긴다")
        void doesNotThrowOnInvalidJson() {
            // Given
            var message = MessageBuilder.withPayload("INVALID_JSON")
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "eco-turtle/robots/TURTLE-001/events")
                    .build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
            verify(uplinkEventPort, never()).publishTrashDetection(any(), any());
        }

        @Test
        @DisplayName("eco-turtle 이 아닌 root segment 토픽은 예외 없이 무시한다")
        void ignoresNonEcoTurtleRoot() throws Exception {
            // Given
            String json = buildEnvelopeJson("trash_detected", Map.of());
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "turtle/robots/TURTLE-001/events")
                    .build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
            verify(uplinkEventPort, never()).publishTrashDetection(any(), any());
        }
    }
}
