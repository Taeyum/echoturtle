package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.application.event.RobotPoseReceivedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * 로봇 위치 MQTT 메시지 핸들러 — 검증 완료된 DTO 를 Spring 이벤트로 변환하여 발행한다.
 *
 * @since 2026-05
 */
@Component
@RequiredArgsConstructor
public class RobotPoseMessageHandler {

    private final ApplicationEventPublisher eventPublisher;

    /**
     * 로봇 위치 payload 를 {@link RobotPoseReceivedEvent} 로 변환하여 발행한다.
     *
     * @param parsedTopic topic 파싱 결과 (deviceId 포함)
     * @param payload     역직렬화 및 검증 완료된 IoT JSON payload
     * @since 2026-05
     */
    public void handle(final ParsedIotTopic parsedTopic, final RobotPosePayload payload) {
        this.eventPublisher.publishEvent(new RobotPoseReceivedEvent(parsedTopic.deviceId(), payload));
    }
}
