package kr.echoturtle.monolithicapp.iot.adapter.out.mqtt;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.monolithicapp.common.error.BusinessException;
import kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.dto.CommandEnvelope;
import kr.echoturtle.monolithicapp.iot.adapter.out.mqtt.dto.ManualControlEnvelope;
import kr.echoturtle.monolithicapp.iot.application.port.out.RobotCommandPublisher;
import kr.echoturtle.monolithicapp.iot.error.IotErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

/**
 * {@link RobotCommandPublisher} 의 MQTT 어댑터 구현체.
 *
 * <p>{@code iotOutboundChannel} 로 message 를 보내면 {@code MqttConfig} 의
 * {@link org.springframework.integration.mqtt.outbound.Mqttv5PahoMessageHandler} 가
 * publish 한다. 토픽은 메시지 헤더 {@link MqttHeaders#TOPIC} 으로 주입.</p>
 *
 * <p>envelope → JSON 직렬화는 Jackson {@link ObjectMapper}. record 의
 * {@code @JsonProperty} 어노테이션으로 snake_case 변환 자동.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
public class MqttRobotCommandPublisher implements RobotCommandPublisher {

    private static final String TOPIC_COMMANDS_PREFIX = "eco-turtle/robots/";
    private static final String TOPIC_COMMANDS_SUFFIX = "/commands";
    private static final String TOPIC_MANUAL_SUFFIX = "/manual-control";

    private final MessageChannel outboundChannel;
    private final ObjectMapper objectMapper;

    public MqttRobotCommandPublisher(
            @Qualifier("iotOutboundChannel") final MessageChannel outboundChannel,
            final ObjectMapper objectMapper
    ) {
        this.outboundChannel = outboundChannel;
        this.objectMapper = objectMapper;
    }

    @Override
    public void publishCommand(final String robotId, final CommandEnvelope envelope) {
        final String topic = TOPIC_COMMANDS_PREFIX + robotId + TOPIC_COMMANDS_SUFFIX;
        sendWithTopic(topic, envelope, "command", envelope.commandId());
    }

    @Override
    public void publishManualControl(final String robotId, final ManualControlEnvelope envelope) {
        final String topic = TOPIC_COMMANDS_PREFIX + robotId + TOPIC_MANUAL_SUFFIX;
        sendWithTopic(topic, envelope, "manual_control", envelope.commandId());
    }

    private void sendWithTopic(final String topic, final Object envelope, final String kind, final String commandId) {
        final String json;
        try {
            json = this.objectMapper.writeValueAsString(envelope);
        } catch (final JsonProcessingException e) {
            log.warn("iot.mqtt.out.serialize.fail kind={} commandId={} error={}", kind, commandId, e.getMessage());
            throw new BusinessException(IotErrorCode.ROBOT_COMMAND_SERIALIZE_FAILED, e);
        }

        final Message<String> message = MessageBuilder.withPayload(json)
                .setHeader(MqttHeaders.TOPIC, topic)
                .build();

        try {
            this.outboundChannel.send(message);
            log.info("iot.mqtt.out.publish kind={} topic={} commandId={}", kind, topic, commandId);
        } catch (final MessagingException e) {
            log.warn("iot.mqtt.out.publish.fail kind={} topic={} commandId={} error={}",
                    kind, topic, commandId, e.getMessage());
            throw new BusinessException(IotErrorCode.ROBOT_COMMAND_PUBLISH_FAILED, e);
        }
    }
}
