package kr.echoturtle.mqttbridge.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import kr.echoturtle.mqttbridge.domain.MqttBridgeTopics;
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

    /**
     * Jetson embedded 구독 contract — MqttBridgeTopics 상수에서 파생한다.
     * {@link MqttBridgeTopics#MQTT_ROBOT_COMMANDS_PATTERN} 이 변경되면 여기도 함께 실패하여
     * embedded contract 변경을 즉시 인지할 수 있다 (regression 방지).
     */
    private static final String EXPECTED_TOPIC_PATTERN = MqttBridgeTopics.MQTT_ROBOT_COMMANDS_PATTERN;
    private static final String EXPECTED_TOPIC_PREFIX = "eco-turtle/robots/";
    private static final String EXPECTED_TOPIC_SUFFIX = "/commands";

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
        @DisplayName("[Happy] 로봇 명령을 eco-turtle/robots/{robotId}/commands 토픽으로 발행한다 (Jetson embedded contract)")
        void publishesCommandToEcoTurtleRobotsTopic() {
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
            String topic = (String) sent.getHeaders().get(MqttHeaders.TOPIC);
            // Regression assertion: embedded Jetson 구독 contract 와 일치해야 한다
            String expectedTopic = String.format(EXPECTED_TOPIC_PATTERN, "TURTLE-001");
            assertThat(topic)
                    .as("MQTT downlink topic 은 MqttBridgeTopics.MQTT_ROBOT_COMMANDS_PATTERN 으로 생성한 값과 일치해야 한다")
                    .isEqualTo(expectedTopic);
            assertThat(sent.getPayload()).contains("MOVE");
            assertThat(sent.getPayload()).contains("TURTLE-001");
        }

        @Test
        @DisplayName("[Happy] topic 구조가 eco-turtle/robots/{robotId}/commands 패턴을 준수한다 (robotId 치환 검증)")
        void topicContainsRobotIdBetweenPrefixAndSuffix() {
            // Given — 다른 robotId 로 topic 패턴 일관성 검증
            RobotCommandPayload command = new RobotCommandPayload(
                    "turtle_small_001", "STOP", Map.of());

            // When
            sut.sendCommandToRobot(command);

            // Then
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Message<String>> messageCaptor = ArgumentCaptor.forClass(Message.class);
            verify(mqttDownlinkChannel).send(messageCaptor.capture());

            Message<String> sent = messageCaptor.getValue();
            String topic = (String) sent.getHeaders().get(MqttHeaders.TOPIC);
            assertThat(topic)
                    .startsWith(EXPECTED_TOPIC_PREFIX)
                    .endsWith(EXPECTED_TOPIC_SUFFIX)
                    .contains("turtle_small_001");
            // 전체 topic 문자열 exact match — 상수 참조로 검증하여 문자열 변경 시 즉시 실패
            assertThat(topic).isEqualTo(String.format(EXPECTED_TOPIC_PATTERN, "turtle_small_001"));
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
        @DisplayName("[Edge] QoS 헤더가 1 로 설정된다")
        void setsQosHeader() {
            // Given
            RobotCommandPayload command = new RobotCommandPayload(
                    "TURTLE-003", "PATROL", Map.of());

            // When
            sut.sendCommandToRobot(command);

            // Then
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Message<String>> messageCaptor = ArgumentCaptor.forClass(Message.class);
            verify(mqttDownlinkChannel).send(messageCaptor.capture());

            Message<String> sent = messageCaptor.getValue();
            assertThat(sent.getHeaders().get("mqtt_qos")).isEqualTo(1);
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
