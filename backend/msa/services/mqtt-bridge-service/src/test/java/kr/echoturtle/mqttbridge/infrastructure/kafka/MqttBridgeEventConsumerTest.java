package kr.echoturtle.mqttbridge.infrastructure.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Map;
import kr.echoturtle.mqttbridge.domain.DownlinkCommandPort;
import kr.echoturtle.mqttbridge.domain.RobotCommandPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link MqttBridgeEventConsumer} 단위 테스트.
 *
 * @since 2026-05-10
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("MqttBridgeEventConsumer")
class MqttBridgeEventConsumerTest {

    @Mock
    private DownlinkCommandPort downlinkBridgeService;

    private MqttBridgeEventConsumer sut;
    private SimpleMeterRegistry meterRegistry;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        this.objectMapper = new ObjectMapper();
        this.meterRegistry = new SimpleMeterRegistry();
        this.sut = new MqttBridgeEventConsumer(downlinkBridgeService, objectMapper, meterRegistry);
    }

    @Nested
    @DisplayName("onRobotCommand")
    class OnRobotCommand {

        @Test
        @DisplayName("[Happy] 허용된 ce_source 의 명령 이벤트를 정상 처리한다")
        void processesCommandFromAllowedSource() throws Exception {
            // Given
            String ceSource = "/turtle/robot-device-service";
            RobotCommandPayload command = new RobotCommandPayload("TURTLE-001", "MOVE",
                    Map.of("lat", 37.5, "lng", 127.0));
            String payload = buildCloudEventPayload(command);

            // When
            sut.onRobotCommand(payload, ceSource);

            // Then
            ArgumentCaptor<RobotCommandPayload> captor = ArgumentCaptor.forClass(RobotCommandPayload.class);
            verify(downlinkBridgeService).sendCommandToRobot(captor.capture());
            assertThat(captor.getValue().robotId()).isEqualTo("TURTLE-001");
            assertThat(captor.getValue().command()).isEqualTo("MOVE");
        }

        @Test
        @DisplayName("[Negative] 허용되지 않은 ce_source 는 처리를 거부하고 메트릭을 증가시킨다")
        void rejectsDisallowedCeSource() {
            // Given
            String ceSource = "/turtle/unknown-service";
            String payload = "{\"data\":{\"robotId\":\"TURTLE-001\",\"command\":\"MOVE\",\"params\":{}}}";

            // When
            sut.onRobotCommand(payload, ceSource);

            // Then
            verify(downlinkBridgeService, never()).sendCommandToRobot(any());
            double count = meterRegistry.counter("event_source_mismatch_total",
                    "consumer", "MqttBridgeEventConsumer").count();
            assertThat(count).isEqualTo(1.0);
        }

        @Test
        @DisplayName("[Negative] 유효하지 않은 JSON 페이로드는 예외 없이 로그만 남긴다")
        void doesNotThrowOnInvalidJson() {
            // Given
            String ceSource = "/turtle/robot-device-service";
            String invalidPayload = "INVALID_JSON";

            // When / Then — 예외가 전파되지 않는다
            org.assertj.core.api.Assertions.assertThatCode(
                    () -> sut.onRobotCommand(invalidPayload, ceSource)
            ).doesNotThrowAnyException();
            verify(downlinkBridgeService, never()).sendCommandToRobot(any());
        }

        @Test
        @DisplayName("[Edge] data 필드가 없는 CloudEvent 는 예외 없이 로그만 남긴다")
        void doesNotThrowWhenDataFieldMissing() {
            // Given
            String ceSource = "/turtle/robot-device-service";
            String payloadWithoutData = "{\"id\":\"abc\",\"source\":\"/turtle/robot-device-service\"}";

            // When / Then
            org.assertj.core.api.Assertions.assertThatCode(
                    () -> sut.onRobotCommand(payloadWithoutData, ceSource)
            ).doesNotThrowAnyException();
            verify(downlinkBridgeService, never()).sendCommandToRobot(any());
        }
    }

    private String buildCloudEventPayload(final RobotCommandPayload command) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "id", "test-id",
                "source", "/turtle/robot-device-service",
                "specversion", "1.0",
                "type", "robot.command.issued.v1",
                "data", command
        ));
    }
}
