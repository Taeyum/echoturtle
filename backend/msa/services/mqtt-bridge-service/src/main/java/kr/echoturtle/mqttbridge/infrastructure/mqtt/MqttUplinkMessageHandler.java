package kr.echoturtle.mqttbridge.infrastructure.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.common.event.envelope.MqttEnvelope;
import kr.echoturtle.mqttbridge.domain.TopicParseResult;
import kr.echoturtle.mqttbridge.domain.UplinkEventPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.MessagingException;
import org.springframework.stereotype.Component;

/**
 * MQTT 업링크 메시지를 eco-turtle 4-tier topic + envelope.type 에 따라 라우팅하는 핸들러.
 *
 * <p>수신된 MQTT 토픽을 {@link MqttTopicParser} 로 4-tier 파싱하고,
 * JSON 페이로드를 {@link MqttEnvelope} 로 역직렬화한 후 {@code envelope.type} 으로 분기한다.
 * 토픽 파싱 실패 또는 알 수 없는 type 은 로그만 남기고 정상 반환하여
 * QoS 1 재전송 루프를 방지한다.</p>
 *
 * @since 2026-05-17
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MqttUplinkMessageHandler implements MessageHandler {

    /** trash_detected envelope type 상수. */
    private static final String TYPE_TRASH_DETECTED = "trash_detected";

    /** robot_status envelope type 상수. */
    private static final String TYPE_ROBOT_STATUS = "robot_status";

    private final UplinkEventPort uplinkBridgeService;
    private final ObjectMapper objectMapper;
    private final MqttTopicParser topicParser;

    /**
     * MQTT 인바운드 메시지를 수신하여 topic 파싱 → envelope 디코딩 → type 분기 순으로 처리한다.
     *
     * <p>토픽 파싱 실패, 알 수 없는 envelope.type, JSON 역직렬화 오류 모두 예외를 전파하지 않고
     * 로그만 남긴다.</p>
     *
     * <p>이 구현에서는 모든 예외를 내부 catch 로 처리하며 {@link MessagingException} 을 전파하지 않는다.
     * 시그니처 상의 {@code throws} 절은 {@link MessageHandler} 계약을 따른 것일 뿐이다.</p>
     *
     * @param message Spring Integration {@link Message}
     */
    @Override
    public void handleMessage(final Message<?> message) throws MessagingException {
        final String topic = (String) message.getHeaders().get(MqttHeaders.RECEIVED_TOPIC);
        if (topic == null || topic.isBlank()) {
            log.warn("iot.drop reason=no-topic-header");
            return;
        }

        switch (this.topicParser.parse(topic)) {
            case TopicParseResult.Failure failure -> log.info(
                    "iot.topic.drop topic={} reason={} detail={}", topic, failure.reason(), failure.detail());
            case TopicParseResult.Success success -> this.processParsed(message, topic, success);
        }
    }

    private void processParsed(final Message<?> message, final String topic, final TopicParseResult.Success success) {
        final String deviceId = success.topic().deviceId();
        final String payloadStr = message.getPayload().toString();

        log.debug("MQTT 업링크 수신: deviceType={} deviceId={} channel={} payloadLength={}",
                success.topic().deviceType(), deviceId, success.topic().channel(), payloadStr.length());

        try {
            final MqttEnvelope envelope = this.objectMapper.readValue(payloadStr, MqttEnvelope.class);
            this.dispatchByType(deviceId, envelope, topic);
        } catch (Exception e) {
            log.error("iot.dispatch.error topic={} error={}", topic, e.getMessage(), e);
        }
    }

    /**
     * envelope.type 에 따라 적절한 발행 메서드로 분기한다.
     *
     * <p>현재 Story scope 에서 처리하는 type: {@code trash_detected}, {@code robot_status}.
     * 나머지 type 은 로그만 남기고 후속 Story 에서 연결한다.</p>
     *
     * @param deviceId 장치 식별자
     * @param envelope 디코딩된 MQTT envelope
     * @param topic    원본 MQTT 토픽 (로깅용)
     */
    private void dispatchByType(final String deviceId, final MqttEnvelope envelope, final String topic) {
        switch (envelope.type()) {
            case TYPE_TRASH_DETECTED -> this.uplinkBridgeService.publishTrashDetection(deviceId, envelope);
            case TYPE_ROBOT_STATUS -> {
                log.debug("iot.envelope.robot_status deviceId={} messageId={}", deviceId, envelope.messageId());
                // robot_status 는 후속 Story 에서 RobotStatusPayload 역직렬화 후 publishRobotStatus 연결
            }
            case "bin_status", "bin_event", "error_report", "person_detected",
                    "trash_status_update", "heartbeat", "command_result",
                    "command", "manual_control" -> log.info(
                    "iot.envelope.unhandled-type type={} deviceId={} messageId={} topic={}",
                    envelope.type(), deviceId, envelope.messageId(), topic);
            default -> log.warn(
                    "iot.envelope.unknown-type type={} deviceId={} messageId={} topic={}",
                    envelope.type(), deviceId, envelope.messageId(), topic);
        }
    }
}
