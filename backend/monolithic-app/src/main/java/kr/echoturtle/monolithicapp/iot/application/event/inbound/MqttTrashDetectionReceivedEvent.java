package kr.echoturtle.monolithicapp.iot.application.event.inbound;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;

/**
 * MQTT sensor 토픽 수신 인바운드 이벤트 — Dispatcher 가 발행하고 ReceiveTrashDetectionService 가 소비한다.
 *
 * <p>인바운드 이벤트는 adapter 계층에서 application 계층으로 데이터를 전달하는 용도로만 사용한다.
 * downstream consumer 는 PG commit 후 발행되는 {@code TrashDetectionRecordedEvent} 를 소비해야 한다.</p>
 *
 * @param deviceId topic 에서 추출한 디바이스 식별자
 * @param payload  역직렬화된 IoT JSON payload (DTO 포함)
 * @since 2026-05
 */
public record MqttTrashDetectionReceivedEvent(
        String deviceId,
        TrashDetectionPayload payload
) {
}
