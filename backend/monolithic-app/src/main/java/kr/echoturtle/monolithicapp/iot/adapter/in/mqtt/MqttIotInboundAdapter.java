package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.InvalidMqttPayloadException;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dispatcher.IotMqttDispatcher;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.MqttTopicParser;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.UnsupportedMqttTopicException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.integration.annotation.MessageEndpoint;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.messaging.Message;

/**
 * MQTT Inbound Channel Adapter — 수신 메시지를 topic 파싱 → {@link IotMqttDispatcher} 위임 순으로 처리한다.
 *
 * <p>{@code @ServiceActivator(inputChannel = "iotInboundChannel")} 로 broker EventLoop
 * 와 분리된 Spring Integration 채널에서 동작한다.</p>
 * <p>topic 위반과 payload 위반을 분류된 예외로 구분하여 catch 하며, catch-all silently drop 을 제거한다.
 * 각 위반 사유는 구조화 로그로 기록된다.</p>
 * <p>payload 디코딩과 service 분기는 {@link IotMqttDispatcher} 가 단일 지점에서 수행한다.</p>
 * <p>{@link IotMqttDispatcher#dispatch} 에서 발생하는 예측 불가능한 {@link Exception} 은
 * catch 하여 로그만 남기고 MQTT broker 로 예외를 전파하지 않는다.
 * 이를 통해 QoS 1 retry 무한루프를 방지한다.
 * {@link Error} 계열 (OOM, StackOverflow 등) 은 catch 하지 않는다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@MessageEndpoint
@RequiredArgsConstructor
public class MqttIotInboundAdapter {

    private final MqttTopicParser topicParser;
    private final IotMqttDispatcher dispatcher;

    /**
     * MQTT 수신 메시지를 topic 파싱 → dispatcher 위임 순으로 처리한다.
     *
     * <p>topic 위반({@link UnsupportedMqttTopicException}) 과 payload 위반({@link InvalidMqttPayloadException}) 을
     * 각각 별도 catch 블록으로 처리하여 사유를 구조화 로그로 남긴다.</p>
     * <p>그 외 예측 불가능한 {@link Exception} 은 {@code iot.dispatch.error} 로 로깅하고
     * 예외 전파를 차단하여 QoS 1 retry 무한루프를 방지한다.</p>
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
            this.dispatcher.dispatch(parsedTopic, payloadBytes);
        } catch (InvalidMqttPayloadException ex) {
            log.warn("iot.payload.drop topic={} reason={} detail={}",
                    topic, ex.getReason(), ex.getMessage());
        } catch (Exception ex) {
            // 예측 불가능한 RuntimeException 을 포함한 모든 Exception 차단
            // MQTT broker 로 예외가 전파되면 QoS 1 재전송 루프가 발생하므로 여기서 차단한다.
            // Error 계열(OOM, StackOverflowError 등)은 catch 하지 않는다.
            log.error("iot.dispatch.error topic={} error={}", topic, ex.getMessage(), ex);
        }
    }
}
