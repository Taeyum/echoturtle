package kr.echoturtle.mqttbridge.infrastructure.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.mqttbridge.domain.RobotStatusPayload;
import kr.echoturtle.mqttbridge.domain.RobotTelemetryPayload;
import kr.echoturtle.mqttbridge.domain.TrashDetectionPayload;
import kr.echoturtle.mqttbridge.domain.UplinkEventPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.MessagingException;
import org.springframework.stereotype.Component;

/**
 * MQTT 업링크 메시지를 토픽 패턴에 따라 라우팅하는 핸들러.
 *
 * <p>MQTT 토픽 ({@code robot/{robotId}/status}, {@code robot/{robotId}/telemetry}) 에 따라
 * 페이로드를 역직렬화하고 {@link UplinkEventPort} 에 위임한다.</p>
 *
 * @since 2026-05-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MqttUplinkMessageHandler implements MessageHandler {

    private static final String TOPIC_STATUS_SUFFIX = "/status";
    private static final String TOPIC_TELEMETRY_SUFFIX = "/telemetry";
    private static final String TOPIC_TRASH_SUFFIX = "/trash";

    private final UplinkEventPort uplinkBridgeService;
    private final ObjectMapper objectMapper;

    /**
     * MQTT 인바운드 메시지를 수신하여 토픽 패턴에 맞게 처리한다.
     *
     * <p>수신된 MQTT 토픽 헤더에서 deviceId 를 추출하고 페이로드를 역직렬화하여
     * {@link UplinkEventPort} 에 위임한다. 알 수 없는 토픽 패턴은 경고 로그만 남긴다.</p>
     *
     * @param message Spring Integration {@link Message}
     * @throws MessagingException 메시지 처리 중 복구 불가능한 오류 발생 시
     */
    @Override
    public void handleMessage(final Message<?> message) throws MessagingException {
        String topic = (String) message.getHeaders().get(MqttHeaders.RECEIVED_TOPIC);
        String payloadStr = message.getPayload().toString();

        if (topic == null || topic.isBlank()) {
            log.warn("MQTT 업링크 메시지에 토픽 헤더가 없습니다");
            return;
        }

        log.debug("MQTT 업링크 수신: topic={}, payloadLength={}", topic, payloadStr.length());

        try {
            String deviceId = extractDeviceId(topic);
            if (topic.endsWith(TOPIC_STATUS_SUFFIX)) {
                RobotStatusPayload payload = this.objectMapper.readValue(payloadStr, RobotStatusPayload.class);
                this.uplinkBridgeService.publishRobotStatus(deviceId, payload);
            } else if (topic.endsWith(TOPIC_TELEMETRY_SUFFIX)) {
                RobotTelemetryPayload payload = this.objectMapper.readValue(payloadStr, RobotTelemetryPayload.class);
                this.uplinkBridgeService.publishRobotTelemetry(deviceId, payload);
            } else if (topic.endsWith(TOPIC_TRASH_SUFFIX)) {
                TrashDetectionPayload payload = this.objectMapper.readValue(payloadStr, TrashDetectionPayload.class);
                this.uplinkBridgeService.publishTrashDetection(deviceId, payload);
            } else {
                log.warn("처리되지 않은 MQTT 토픽 패턴: topic={}", topic);
            }
        } catch (Exception e) {
            log.error("MQTT 업링크 메시지 처리 실패: topic={}, error={}", topic, e.getMessage(), e);
        }
    }

    /**
     * MQTT 토픽 경로에서 deviceId 세그먼트를 추출한다.
     *
     * <p>토픽 형식: {@code robot/{deviceId}/{type}}</p>
     *
     * @param topic MQTT 토픽 경로
     * @return deviceId 문자열
     * @throws IllegalArgumentException 토픽 형식이 유효하지 않은 경우
     */
    private String extractDeviceId(final String topic) {
        String[] segments = topic.split("/");
        if (segments.length < 3) {
            throw new IllegalArgumentException("유효하지 않은 MQTT 토픽 형식: " + topic);
        }
        return segments[1];
    }
}
