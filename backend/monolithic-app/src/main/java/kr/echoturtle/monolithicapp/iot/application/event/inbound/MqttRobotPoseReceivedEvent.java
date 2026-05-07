package kr.echoturtle.monolithicapp.iot.application.event.inbound;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.RobotPosePayload;

/**
 * MQTT pose 토픽 수신 인바운드 이벤트 — Dispatcher 가 발행하고 ReceiveRobotPoseService 가 소비한다.
 *
 * <p>pose 는 QoS 0 (손실 허용). {@code @Async @EventListener} 로 비동기 처리한다.
 * downstream consumer 는 PG upsert 후 발행되는 {@code RobotPositionRecordedEvent} 를 소비해야 한다.</p>
 *
 * @param deviceId topic 에서 추출한 디바이스 식별자
 * @param payload  역직렬화된 IoT JSON payload (DTO 포함)
 * @since 2026-05
 */
public record MqttRobotPoseReceivedEvent(
        String deviceId,
        RobotPosePayload payload
) {
}
