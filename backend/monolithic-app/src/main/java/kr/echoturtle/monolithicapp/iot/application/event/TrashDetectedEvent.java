package kr.echoturtle.monolithicapp.iot.application.event;

import kr.echoturtle.monolithicapp.iot.adapter.in.mqtt.dto.TrashDetectionPayload;

/**
 * 쓰레기 검출 MQTT 메시지 수신 Spring 이벤트 — Inbound Adapter 가 발행하고 Service 가 소비한다.
 *
 * <p>in-process Spring Event 를 매개체로 MQTT subscriber thread 와
 * DB 쓰기 thread 를 분리하여 broker EventLoop 를 보호한다.</p>
 *
 * @param deviceId topic 에서 추출한 디바이스 식별자
 * @param payload  역직렬화된 IoT JSON payload
 * @since 2026-05
 */
public record TrashDetectedEvent(
        String deviceId,
        TrashDetectionPayload payload
) {
}
