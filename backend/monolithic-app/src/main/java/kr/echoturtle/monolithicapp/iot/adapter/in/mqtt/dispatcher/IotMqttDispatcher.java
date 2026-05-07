package kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dispatcher;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.decoder.MqttPayloadDecoder;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.CommandAckPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotStatusPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;
import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.parser.ParsedIotTopic;
import kr.echoturtle.monolithicapp.iot.application.event.inbound.MqttRobotPoseReceivedEvent;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveCommandAckUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveRobotPoseUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveRobotStatusUseCase;
import kr.echoturtle.monolithicapp.iot.application.port.in.ReceiveTrashDetectionUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 파싱된 topic + 디코딩된 raw payload 를 topic purpose 별 service 로 분기한다.
 *
 * <p>sensor/status/ack 는 동기 DB commit-aware path 로 직접 service 를 호출한다.
 * pose 만 인바운드 이벤트를 발행하여 {@code @Async @EventListener} 비동기 처리를 유지한다.</p>
 * <p>payload 디코딩은 dispatcher 가 단일 지점에서 수행하며, 외부에서 {@link MqttPayloadDecoder} 를
 * 직접 호출하지 않는다.</p>
 *
 * @since 2026-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IotMqttDispatcher {

    private final MqttPayloadDecoder decoder;
    private final ReceiveTrashDetectionUseCase receiveTrashDetection;
    private final ReceiveRobotPoseUseCase receiveRobotPose;
    private final ReceiveRobotStatusUseCase receiveRobotStatus;
    private final ReceiveCommandAckUseCase receiveCommandAck;

    /**
     * raw payload 바이트를 디코딩하여 topic purpose 에 따라 적절한 service 로 분기한다.
     *
     * <p>SENSOR/STATUS/ACK 는 동기 호출. POSE 는 {@link MqttRobotPoseReceivedEvent} 를 발행하여 비동기 처리한다.</p>
     *
     * @param topic        파싱 완료된 topic 정보 (deviceId, purpose 포함)
     * @param payloadBytes raw MQTT payload 바이트
     * @since 2026-05
     */
    public void dispatch(final ParsedIotTopic topic, final byte[] payloadBytes) {
        switch (topic.purpose()) {
            case SENSOR -> {
                final TrashDetectionPayload dto = this.decoder.decode(payloadBytes, TrashDetectionPayload.class);
                this.receiveTrashDetection.handle(topic.deviceId(), dto);
            }
            case POSE -> {
                final RobotPosePayload dto = this.decoder.decode(payloadBytes, RobotPosePayload.class);
                this.receiveRobotPose.handleAsync(new MqttRobotPoseReceivedEvent(topic.deviceId(), dto));
            }
            case STATUS -> {
                final RobotStatusPayload dto = this.decoder.decode(payloadBytes, RobotStatusPayload.class);
                this.receiveRobotStatus.handle(topic.deviceId(), dto);
            }
            case ACK -> {
                final CommandAckPayload dto = this.decoder.decode(payloadBytes, CommandAckPayload.class);
                this.receiveCommandAck.handle(topic.deviceId(), dto);
            }
        }
    }
}
