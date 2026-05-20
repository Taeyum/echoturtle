package kr.echoturtle.mqttbridge.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Objects;
import kr.echoturtle.mqttbridge.domain.DownlinkCommandPort;
import kr.echoturtle.mqttbridge.domain.MqttBridgeTopics;
import kr.echoturtle.mqttbridge.domain.RobotCommandPayload;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

/**
 * Kafka 명령 이벤트를 MQTT 다운링크로 전달하는 서비스.
 *
 * <p>Kafka {@code turtle.robot.command.v1} 토픽에서 소비한 명령 이벤트를
 * MQTT {@code eco-turtle/robots/{robotId}/commands} 토픽으로 발행한다.
 * Jetson(embedded)은 이 토픽을 구독하므로 topic 문자열 변경 시 embedded contract 와의
 * 정합 여부를 반드시 확인해야 한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DownlinkBridgeService implements DownlinkCommandPort {

    private final MessageChannel mqttDownlinkChannel;
    private final ObjectMapper objectMapper;

    /**
     * 로봇 명령을 MQTT 다운링크 채널을 통해 해당 로봇에 전달한다.
     *
     * <p>명령 페이로드를 JSON 으로 직렬화하여 {@code eco-turtle/robots/{robotId}/commands} MQTT 토픽으로 발행한다.
     * 직렬화 실패 시 로그를 남기고 조용히 실패하여 Kafka consumer offset 이 진행된다.</p>
     *
     * @param command 로봇 명령 페이로드
     */
    public void sendCommandToRobot(final RobotCommandPayload command) {
        Objects.requireNonNull(command, "command 는 null 일 수 없습니다");
        Objects.requireNonNull(command.robotId(), "command.robotId 는 null 일 수 없습니다");

        String mqttTopic = String.format(MqttBridgeTopics.MQTT_ROBOT_COMMANDS_PATTERN, command.robotId());
        try {
            String json = this.objectMapper.writeValueAsString(command);
            this.mqttDownlinkChannel.send(
                    MessageBuilder.withPayload(json)
                            .setHeader(MqttHeaders.TOPIC, mqttTopic)
                            .setHeader("mqtt_qos", 1)
                            .build()
            );
            log.debug("MQTT 다운링크 발행 성공: topic={}, command={}", mqttTopic, command.command());
        } catch (JsonProcessingException e) {
            log.error("로봇 명령 직렬화 실패: robotId={}, command={}", command.robotId(), command.command(), e);
        }
    }
}
