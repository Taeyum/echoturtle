package kr.echoturtle.mqttbridge.infrastructure.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.OffsetDateTime;
import kr.echoturtle.mqttbridge.domain.UplinkEventPort;
import kr.echoturtle.mqttbridge.domain.RobotStatusPayload;
import kr.echoturtle.mqttbridge.domain.RobotTelemetryPayload;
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

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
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
        @DisplayName("[Negative] 토픽 헤더가 없는 메시지는 예외 없이 무시한다")
        void ignoresMessageWithoutTopicHeader() {
            // Given
            var message = MessageBuilder.withPayload("{}").build();

            // When / Then — 예외가 전파되지 않는다
            org.assertj.core.api.Assertions.assertThatCode(
                    () -> sut.handleMessage(message)
            ).doesNotThrowAnyException();
            verify(uplinkBridgeService, never()).publishRobotStatus(any(), any());
            verify(uplinkBridgeService, never()).publishRobotTelemetry(any(), any());
        }

        @Test
        @DisplayName("[Edge] 알 수 없는 토픽 패턴은 예외 없이 경고 로그만 남긴다")
        void ignoresUnknownTopicPattern() {
            // Given
            var message = MessageBuilder.withPayload("{}")
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "robot/TURTLE-001/unknown")
                    .build();

            // When / Then
            org.assertj.core.api.Assertions.assertThatCode(
                    () -> sut.handleMessage(message)
            ).doesNotThrowAnyException();
            verify(uplinkBridgeService, never()).publishRobotStatus(any(), any());
        }

        @Test
        @DisplayName("[Negative] 유효하지 않은 JSON 페이로드는 예외 없이 로그만 남긴다")
        void doesNotThrowOnInvalidJson() {
            // Given
            var message = MessageBuilder.withPayload("INVALID_JSON")
                    .setHeader(MqttHeaders.RECEIVED_TOPIC, "robot/TURTLE-001/status")
                    .build();

            // When / Then
            org.assertj.core.api.Assertions.assertThatCode(
                    () -> sut.handleMessage(message)
            ).doesNotThrowAnyException();
        }
    }
}
