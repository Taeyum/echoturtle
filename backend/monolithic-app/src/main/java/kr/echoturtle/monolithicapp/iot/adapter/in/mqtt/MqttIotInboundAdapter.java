package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.CommandAckMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.RobotPoseMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.RobotStatusMessageHandler;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler.TrashDetectionMessageHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.integration.annotation.MessageEndpoint;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.messaging.Message;

/**
 * MQTT Inbound Channel Adapter — 수신 메시지를 topic 으로 라우팅하여 각 핸들러에 위임한다.
 *
 * <p>{@code @ServiceActivator(inputChannel = "iotInboundChannel")} 로 broker EventLoop
 * 와 분리된 Spring Integration 채널에서 동작한다.</p>
 * <p>topic suffix 로 4종을 구분한다 — sensor/pose/status/ack.</p>
 *
 * @since 2026-05
 */
@Slf4j
@MessageEndpoint
@RequiredArgsConstructor
public class MqttIotInboundAdapter {

    private final ObjectMapper objectMapper;
    private final TrashDetectionMessageHandler trashDetectionHandler;
    private final RobotPoseMessageHandler robotPoseHandler;
    private final RobotStatusMessageHandler robotStatusHandler;
    private final CommandAckMessageHandler commandAckHandler;

    /**
     * MQTT 수신 메시지를 topic suffix 에 따라 적절한 핸들러에 라우팅한다.
     *
     * <p>역직렬화 실패 또는 알 수 없는 topic 은 경고 로그만 남기고 silently drop 한다.
     * MQTT QoS 1 재전송과 협동하여 과도한 예외 전파를 방지한다.</p>
     *
     * @param message Spring Integration Message (헤더: mqtt_receivedTopic, 페이로드: byte[])
     * @since 2026-05
     */
    @ServiceActivator(inputChannel = "iotInboundChannel")
    public void route(final Message<byte[]> message) {
        final String topic = (String) message.getHeaders().get("mqtt_receivedTopic");
        if (topic == null) {
            log.warn("IoT 수신 메시지에 mqtt_receivedTopic 헤더가 없습니다. 메시지를 버립니다.");
            return;
        }

        final String deviceId = extractDeviceId(topic);
        final byte[] payloadBytes = message.getPayload();

        try {
            if (topic.endsWith("/sensor/in")) {
                final TrashDetectionPayload payload = this.objectMapper.readValue(payloadBytes, TrashDetectionPayload.class);
                this.trashDetectionHandler.handle(deviceId, payload);
            } else if (topic.endsWith("/pose/in")) {
                final RobotPosePayload payload = this.objectMapper.readValue(payloadBytes, RobotPosePayload.class);
                this.robotPoseHandler.handle(deviceId, payload);
            } else if (topic.endsWith("/status/in")) {
                final RobotStatusPayload payload = this.objectMapper.readValue(payloadBytes, RobotStatusPayload.class);
                this.robotStatusHandler.handle(deviceId, payload);
            } else if (topic.endsWith("/ack/in")) {
                final CommandAckPayload payload = this.objectMapper.readValue(payloadBytes, CommandAckPayload.class);
                this.commandAckHandler.handle(deviceId, payload);
            } else {
                log.warn("알 수 없는 IoT topic — 라우팅 불가: topic={}", topic);
            }
        } catch (Exception e) {
            // baseline 단계 catch-all silently drop — 후속 transport hardening 단계에서 메트릭 카운터 + 분류된 예외 처리로 교체 예정
            log.warn("IoT 메시지 처리 실패 — silently drop: topic={}, error={}", topic, e.getMessage(), e);
        }
    }

    /**
     * MQTT topic 에서 deviceId segment 를 추출한다.
     *
     * <p>topic 패턴: {@code turtle/{deviceId}/{purpose}/in}</p>
     *
     * @param topic MQTT topic 문자열
     * @return 추출된 deviceId, 추출 실패 시 "unknown"
     * @since 2026-05
     */
    static String extractDeviceId(final String topic) {
        // turtle/{deviceId}/{purpose}/in → segments[1]
        final String[] segments = topic.split("/", -1);
        if (segments.length >= 2) {
            return segments[1];
        }
        return "unknown";
    }
}
