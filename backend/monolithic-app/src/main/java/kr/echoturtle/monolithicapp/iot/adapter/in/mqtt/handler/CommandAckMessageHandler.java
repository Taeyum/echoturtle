package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveCommandAckUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 명령 ACK MQTT 메시지 핸들러 — 검증 완료된 DTO 를 동기 service 에 직접 위임한다.
 *
 * <p>이전에는 Spring 이벤트를 발행하는 방식이었으나,
 * 현재는 {@link ReceiveCommandAckUseCase} 를 동기 호출하여 commit-aware path 를 보장한다.</p>
 *
 * @since 2026-05
 */
@Component
@RequiredArgsConstructor
public class CommandAckMessageHandler {

    private final ReceiveCommandAckUseCase receiveCommandAck;

    /**
     * 명령 ACK payload 를 동기 service 에 직접 위임한다.
     *
     * @param parsedTopic topic 파싱 결과 (deviceId 포함)
     * @param payload     역직렬화 및 검증 완료된 IoT JSON payload
     * @since 2026-05
     */
    public void handle(final ParsedIotTopic parsedTopic, final CommandAckPayload payload) {
        this.receiveCommandAck.handle(parsedTopic.deviceId(), payload);
    }
}
