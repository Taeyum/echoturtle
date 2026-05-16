package kr.echoturtle.mqttbridge.infrastructure.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import kr.echoturtle.mqttbridge.domain.RobotStatusPayload;
import kr.echoturtle.mqttbridge.domain.RobotTelemetryPayload;
import kr.echoturtle.mqttbridge.domain.TrashDetectionPayload;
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
 * @since 2026-05-10
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("MqttUplinkMessageHandler")
class MqttUplinkMessageHandlerTest {

    @Mock
    private UplinkEventPort uplinkBridgeService;

    private MqttUplinkMessageHandler sut;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        this.sut = new MqttUplinkMessageHandler(uplinkBridgeService, mapper);
    }

    @Nested
    @DisplayName("handleMessage")
    class HandleMessage {

        @Test
        @DisplayName("[Happy] status 토픽 메시지를 올바른 robotId 로 라우팅한다")
        void routesStatusTopicToCorrectRobotId() throws Exception {
            // Given
            RobotStatusPayload payload = new RobotStatusPayload(
                    "TURTLE-001", "IDLE", 80, 37.5, 127.0, OffsetDateTime.now());
            String json = new ObjectMapper().registerModule(new JavaTimeModule())
                    .writeValueAsString(payload);
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "robot/TURTLE-001/status")
                    .build();

            // When
            sut.handleMessage(message);

            // Then
            ArgumentCaptor<String> robotIdCaptor = ArgumentCaptor.forClass(String.class);
            verify(uplinkBridgeService).publishRobotStatus(robotIdCaptor.capture(), any());
            assertThat(robotIdCaptor.getValue()).isEqualTo("TURTLE-001");
        }

        @Test
        @DisplayName("[Happy] telemetry 토픽 메시지를 올바른 robotId 로 라우팅한다")
        void routesTelemetryTopicToCorrectRobotId() throws Exception {
            // Given
            RobotTelemetryPayload payload = new RobotTelemetryPayload(
                    "TURTLE-002", Map.of("speed", 1.5), OffsetDateTime.now());
            String json = new ObjectMapper().registerModule(new JavaTimeModule())
                    .writeValueAsString(payload);
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "robot/TURTLE-002/telemetry")
                    .build();

            // When
            sut.handleMessage(message);

            // Then
            verify(uplinkBridgeService).publishRobotTelemetry(eq("TURTLE-002"), any());
        }

        @Test
        @DisplayName("[Happy] trash 토픽 메시지를 올바른 deviceId 로 라우팅한다")
        void routesTrashTopicToCorrectDeviceId() throws Exception {
            // Given
            TrashDetectionPayload payload = new TrashDetectionPayload(
                    "TRASH-001", "TURTLE-003", 1, "plastic_bottle", "DETECTED",
                    OffsetDateTime.now(), UUID.randomUUID(),
                    new TrashDetectionPayload.Position(1.0, 2.0, 0.0),
                    new TrashDetectionPayload.Size(0.1, 0.2, 0.1),
                    0.95, "https://example.com/img.jpg");
            String json = new ObjectMapper().registerModule(new JavaTimeModule())
                    .writeValueAsString(payload);
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "robot/TURTLE-003/trash")
                    .build();

            // When
            sut.handleMessage(message);

            // Then
            ArgumentCaptor<String> deviceIdCaptor = ArgumentCaptor.forClass(String.class);
            verify(uplinkBridgeService).publishTrashDetection(deviceIdCaptor.capture(), any());
            assertThat(deviceIdCaptor.getValue()).isEqualTo("TURTLE-003");
        }

        @Test
        @DisplayName("[Happy] trash 토픽 수신 시 status/telemetry publish 는 호출되지 않는다")
        void doesNotRouteTrashTopicToOtherHandlers() throws Exception {
            // Given
            TrashDetectionPayload payload = new TrashDetectionPayload(
                    "TRASH-002", "TURTLE-004", 2, "can", "TRACKED",
                    OffsetDateTime.now(), null,
                    new TrashDetectionPayload.Position(0.5, 1.0, 0.0),
                    new TrashDetectionPayload.Size(0.08, 0.12, 0.08),
                    0.87, null);
            String json = new ObjectMapper().registerModule(new JavaTimeModule())
                    .writeValueAsString(payload);
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "robot/TURTLE-004/trash")
                    .build();

            // When
            sut.handleMessage(message);

            // Then
            verify(uplinkBridgeService, never()).publishRobotStatus(any(), any());
            verify(uplinkBridgeService, never()).publishRobotTelemetry(any(), any());
        }

        @Test
        @DisplayName("[Edge] trash 토픽에 raidId=null 페이로드도 예외 없이 처리한다")
        void handlesTrashPayloadWithNullRaidId() throws Exception {
            // Given
            TrashDetectionPayload payload = new TrashDetectionPayload(
                    "TRASH-003", "TURTLE-005", 3, "paper_cup", "LOST",
                    OffsetDateTime.now(), null,
                    new TrashDetectionPayload.Position(0.0, 0.0, 0.0),
                    new TrashDetectionPayload.Size(0.0, 0.0, 0.0),
                    0.55, null);
            String json = new ObjectMapper().registerModule(new JavaTimeModule())
                    .writeValueAsString(payload);
            var message = MessageBuilder.withPayload(json)
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "robot/TURTLE-005/trash")
                    .build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("[Negative] 토픽 헤더가 없는 메시지는 예외 없이 무시한다")
        void ignoresMessageWithoutTopicHeader() {
            // Given
            var message = MessageBuilder.withPayload("{}").build();

            // When / Then — 예외가 전파되지 않는다
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
            verify(uplinkBridgeService, never()).publishRobotStatus(any(), any());
            verify(uplinkBridgeService, never()).publishRobotTelemetry(any(), any());
            verify(uplinkBridgeService, never()).publishTrashDetection(any(), any());
        }

        @Test
        @DisplayName("[Edge] 알 수 없는 토픽 패턴은 예외 없이 경고 로그만 남긴다")
        void ignoresUnknownTopicPattern() {
            // Given
            var message = MessageBuilder.withPayload("{}")
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "robot/TURTLE-001/unknown")
                    .build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
            verify(uplinkBridgeService, never()).publishRobotStatus(any(), any());
            verify(uplinkBridgeService, never()).publishTrashDetection(any(), any());
        }

        @Test
        @DisplayName("[Negative] 유효하지 않은 JSON 페이로드는 예외 없이 로그만 남긴다")
        void doesNotThrowOnInvalidJson() {
            // Given
            var message = MessageBuilder.withPayload("INVALID_JSON")
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "robot/TURTLE-001/status")
                    .build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("[Negative] trash 토픽에 유효하지 않은 JSON 페이로드는 예외 없이 로그만 남긴다")
        void doesNotThrowOnInvalidJsonForTrashTopic() {
            // Given
            var message = MessageBuilder.withPayload("INVALID_JSON")
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "robot/TURTLE-001/trash")
                    .build();

            // When / Then
            assertThatCode(() -> sut.handleMessage(message)).doesNotThrowAnyException();
            verify(uplinkBridgeService, never()).publishTrashDetection(any(), any());
        }
    }
}
