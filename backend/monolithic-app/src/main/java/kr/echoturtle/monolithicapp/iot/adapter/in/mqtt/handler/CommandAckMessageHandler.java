package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.application.event.CommandAckedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * 명령 ACK MQTT 메시지 핸들러 — 검증 완료된 DTO 를 Spring 이벤트로 변환하여 발행한다.
 *
 * @since 2026-05
 */
@Component
@RequiredArgsConstructor
public class CommandAckMessageHandler {

    private final ApplicationEventPublisher eventPublisher;

    /**
     * 명령 ACK payload 를 {@link CommandAckedEvent} 로 변환하여 발행한다.
     *
     * @param parsedTopic topic 파싱 결과 (deviceId 포함)
     * @param payload     역직렬화 및 검증 완료된 IoT JSON payload
     * @since 2026-05
     */
    public void handle(final ParsedIotTopic parsedTopic, final CommandAckPayload payload) {
        this.eventPublisher.publishEvent(new CommandAckedEvent(parsedTopic.deviceId(), payload));
    }
}
