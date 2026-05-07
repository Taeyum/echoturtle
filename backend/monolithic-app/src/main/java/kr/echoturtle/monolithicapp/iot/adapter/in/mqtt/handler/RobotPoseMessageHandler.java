package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.handler;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.application.event.inbound.MqttRobotPoseReceivedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveRobotPoseUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 로봇 위치 MQTT 메시지 핸들러 — 검증 완료된 DTO 를 인바운드 이벤트로 변환하여 비동기 service 에 위임한다.
 *
 * <p>pose 는 QoS 0 (손실 허용) 이므로 {@link ReceiveRobotPoseUseCase#handleAsync} 를 통해
 * {@code @Async @EventListener} 비동기 처리를 유지한다.</p>
 *
 * @since 2026-05
 */
@Component
@RequiredArgsConstructor
public class RobotPoseMessageHandler {

    private final ReceiveRobotPoseUseCase receiveRobotPose;

    /**
     * 로봇 위치 payload 를 {@link MqttRobotPoseReceivedEvent} 로 변환하여 비동기 service 에 위임한다.
     *
     * @param parsedTopic topic 파싱 결과 (deviceId 포함)
     * @param payload     역직렬화 및 검증 완료된 IoT JSON payload
     * @since 2026-05
     */
    public void handle(final ParsedIotTopic parsedTopic, final RobotPosePayload payload) {
        this.receiveRobotPose.handleAsync(new MqttRobotPoseReceivedEvent(parsedTopic.deviceId(), payload));
    }
}
