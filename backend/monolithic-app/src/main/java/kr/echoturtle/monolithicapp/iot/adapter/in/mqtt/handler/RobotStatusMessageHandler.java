package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.application.event.RobotStatusReceivedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * 로봇 상태 MQTT 메시지 핸들러 — DTO 를 Spring 이벤트로 변환하여 발행한다.
 *
 * @since 2026-05
 */
@Component
@RequiredArgsConstructor
public class RobotStatusMessageHandler {

    private final ApplicationEventPublisher eventPublisher;

    /**
     * 로봇 상태 payload 를 {@link RobotStatusReceivedEvent} 로 변환하여 발행한다.
     *
     * @param deviceId MQTT topic 에서 추출한 디바이스 식별자
     * @param payload  역직렬화된 IoT JSON payload
     * @since 2026-05
     */
    public void handle(final String deviceId, final RobotStatusPayload payload) {
        this.eventPublisher.publishEvent(new RobotStatusReceivedEvent(deviceId, payload));
    }
}
