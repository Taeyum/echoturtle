package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.InvalidMqttPayloadException;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.MqttPayloadDecoder;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.CommandAckMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.RobotPoseMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.RobotStatusMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.TrashDetectionMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.MqttTopicParser;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.UnsupportedMqttTopicException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.integration.annotation.MessageEndpoint;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.messaging.Message;

/**
 * MQTT Inbound Channel Adapter — 수신 메시지를 topic 파싱 → payload 디코딩 → 핸들러 위임 순으로 처리한다.
 *
 * <p>{@code @ServiceActivator(inputChannel = "iotInboundChannel")} 로 broker EventLoop
 * 와 분리된 Spring Integration 채널에서 동작한다.</p>
 * <p>topic 위반과 payload 위반을 분류된 예외로 구분하여 catch 하며, catch-all silently drop 을 제거한다.
 * 각 위반 사유는 구조화 로그로 기록된다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@MessageEndpoint
@RequiredArgsConstructor
public class MqttIotInboundAdapter {

    private final MqttTopicParser topicParser;
    private final MqttPayloadDecoder payloadDecoder;
    private final TrashDetectionMessageHandler trashDetectionHandler;
    private final RobotPoseMessageHandler robotPoseHandler;
    private final RobotStatusMessageHandler robotStatusHandler;
    private final CommandAckMessageHandler commandAckHandler;

    /**
     * MQTT 수신 메시지를 topic 파싱 → payload 디코딩 → purpose 별 핸들러 위임 순으로 처리한다.
     *
     * <p>topic 위반({@link UnsupportedMqttTopicException}) 과 payload 위반({@link InvalidMqttPayloadException}) 을
     * 각각 별도 catch 블록으로 처리하여 사유를 구조화 로그로 남긴다.</p>
     *
     * @param message Spring Integration Message (헤더: mqtt_receivedTopic, 페이로드: byte[])
     * @since 2026-05
     */
    @ServiceActivator(inputChannel = "iotInboundChannel")
    public void route(final Message<byte[]> message) {
        final String topic = (String) message.getHeaders().get("mqtt_receivedTopic");
        if (topic == null) {
            log.warn("iot.drop reason=no-topic-header");
            return;
        }

        final ParsedIotTopic parsedTopic;
        try {
            parsedTopic = this.topicParser.parse(topic);
        } catch (UnsupportedMqttTopicException ex) {
            log.info("iot.topic.drop topic={} detail={}", topic, ex.getMessage());
            return;
        }

        final byte[] payloadBytes = message.getPayload();
        try {
            dispatch(parsedTopic, payloadBytes);
        } catch (InvalidMqttPayloadException ex) {
            log.warn("iot.payload.drop topic={} reason={} detail={}",
                    topic, ex.getReason(), ex.getMessage());
        }
    }

    /**
     * 파싱된 topic 의 purpose 에 따라 적절한 핸들러에 디코딩 + 위임한다.
     *
     * @param parsedTopic 파싱 완료된 topic 정보
     * @param payloadBytes raw payload 바이트
     * @throws InvalidMqttPayloadException payload 디코딩 또는 검증 실패 시
     */
    private void dispatch(final ParsedIotTopic parsedTopic, final byte[] payloadBytes) {
        switch (parsedTopic.purpose()) {
            case SENSOR -> {
                final TrashDetectionPayload payload = this.payloadDecoder.decode(payloadBytes, TrashDetectionPayload.class);
                this.trashDetectionHandler.handle(parsedTopic, payload);
            }
            case POSE -> {
                final RobotPosePayload payload = this.payloadDecoder.decode(payloadBytes, RobotPosePayload.class);
                this.robotPoseHandler.handle(parsedTopic, payload);
            }
            case STATUS -> {
                final RobotStatusPayload payload = this.payloadDecoder.decode(payloadBytes, RobotStatusPayload.class);
                this.robotStatusHandler.handle(parsedTopic, payload);
            }
            case ACK -> {
                final CommandAckPayload payload = this.payloadDecoder.decode(payloadBytes, CommandAckPayload.class);
                this.commandAckHandler.handle(parsedTopic, payload);
            }
        }
    }
}
