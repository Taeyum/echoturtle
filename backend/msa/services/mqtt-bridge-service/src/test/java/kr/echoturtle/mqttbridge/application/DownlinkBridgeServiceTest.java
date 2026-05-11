package kr.echoturtle.mqttbridge.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import kr.echoturtle.mqttbridge.domain.RobotCommandPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

/**
 * {@link DownlinkBridgeService} 단위 테스트.
 *
 * @since 2026-05-10
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("DownlinkBridgeService")
class DownlinkBridgeServiceTest {

    @Mock
    private MessageChannel mqttDownlinkChannel;

    private DownlinkBridgeService sut;

    @BeforeEach
    void setUp() {
        this.sut = new DownlinkBridgeService(mqttDownlinkChannel, new ObjectMapper());
        // lenient: Negative 테스트(null 입력)에서 send 가 호출되지 않으므로 lenient 처리
        lenient().when(mqttDownlinkChannel.send(any())).thenReturn(true);
    }

    @Nested
    @DisplayName("sendCommandToRobot")
    class SendCommandToRobot {

        @Test
        @DisplayName("[Happy] 로봇 명령을 올바른 MQTT 토픽으로 발행한다")
        void publishesCommandToCorrectMqttTopic() {
            // Given
            RobotCommandPayload command = new RobotCommandPayload(
                    "TURTLE-001", "MOVE", Map.of("lat", 37.5, "lng", 127.0));

            // When
            sut.sendCommandToRobot(command);

            // Then
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Message<String>> messageCaptor = ArgumentCaptor.forClass(Message.class);
            verify(mqttDownlinkChannel).send(messageCaptor.capture());

            Message<String> sent = messageCaptor.getValue();
            // MqttHeaders.TOPIC 상수로 헤더 키를 검증한다
            String topic = (String) sent.getHeaders().get(MqttHeaders.TOPIC);
            assertThat(topic).isEqualTo("robot/TURTLE-001/command");
            assertThat(sent.getPayload()).contains("MOVE");
            assertThat(sent.getPayload()).contains("TURTLE-001");
        }

        @Test
        @DisplayName("[Edge] 빈 params 맵인 경우에도 정상 발행한다")
        void publishesCommandWithEmptyParams() {
            // Given
            RobotCommandPayload command = new RobotCommandPayload("TURTLE-002", "STOP", Map.of());

            // When / Then — 예외가 전파되지 않는다
            assertThatCode(() -> sut.sendCommandToRobot(command)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("[Negative] command 가 null 이면 NullPointerException 을 던진다")
        void throwsOnNullCommand() {
            assertThatThrownBy(() -> sut.sendCommandToRobot(null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        @DisplayName("[Negative] command.robotId 가 null 이면 NullPointerException 을 던진다")
        void throwsOnNullRobotId() {
            RobotCommandPayload command = new RobotCommandPayload(null, "STOP", Map.of());
            assertThatThrownBy(() -> sut.sendCommandToRobot(command))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
